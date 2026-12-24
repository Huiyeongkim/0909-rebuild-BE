package com.gonggugonggu.payment;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TossHttpGatewayTest {
    @Test
    void sendsBasicAuthorizationAndIdempotencyKeyToTossApi() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        AtomicReference<String> authorization = new AtomicReference<>();
        AtomicReference<String> idempotencyKey = new AtomicReference<>();
        AtomicReference<String> requestBody = new AtomicReference<>();
        AtomicReference<String> cancelBody = new AtomicReference<>();
        AtomicReference<String> cancelKey = new AtomicReference<>();
        byte[] response = "{\"paymentKey\":\"payment-1\",\"orderId\":\"order-1\","
                .concat("\"totalAmount\":9000,\"status\":\"DONE\"}")
                .getBytes(StandardCharsets.UTF_8);
        server.createContext("/v1/payments/confirm", exchange -> {
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            idempotencyKey.set(exchange.getRequestHeaders().getFirst("Idempotency-Key"));
            requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        });
        server.createContext("/v1/payments/orders/order-1", exchange -> {
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        });
        server.createContext("/v1/payments/payment-1/cancel", exchange -> {
            cancelKey.set(exchange.getRequestHeaders().getFirst("Idempotency-Key"));
            cancelBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] cancelled = "{\"paymentKey\":\"payment-1\",\"orderId\":\"order-1\","
                    .concat("\"totalAmount\":9000,\"status\":\"CANCELED\"}")
                    .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, cancelled.length);
            exchange.getResponseBody().write(cancelled);
            exchange.close();
        });
        server.start();
        try {
            TossHttpGateway gateway = new TossHttpGateway("test_sk_example",
                    "http://127.0.0.1:" + server.getAddress().getPort());
            TossPayment confirmed = gateway.confirm("payment-1", "order-1", 9000, "confirm-1");
            assertThat(confirmed.status()).isEqualTo("DONE");
            assertThat(gateway.findByOrderId("order-1")).contains(confirmed);
            assertThat(authorization.get()).isEqualTo("Basic " + Base64.getEncoder()
                    .encodeToString("test_sk_example:".getBytes(StandardCharsets.UTF_8)));
            assertThat(idempotencyKey.get()).isEqualTo("confirm-1");
            assertThat(requestBody.get()).contains("\"amount\":9000", "\"orderId\":\"order-1\"");
            assertThat(gateway.cancel("payment-1", "고객 주문 취소", "cancel-1").status())
                    .isEqualTo("CANCELED");
            assertThat(cancelKey.get()).isEqualTo("cancel-1");
            assertThat(cancelBody.get()).contains("\"cancelReason\":\"고객 주문 취소\"");
        } finally {
            server.stop(0);
        }
    }

    @Test
    void rejectsLiveKeysBeforeAnyRequest() {
        assertThatThrownBy(() -> new TossHttpGateway("live_sk_example", "http://127.0.0.1:1"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new TossHttpGateway("live_gsk_example", "http://127.0.0.1:1"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void treatsRateLimitAsTemporaryFailureWithoutChangingPermanentRejections() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        AtomicInteger status = new AtomicInteger(429);
        server.createContext("/v1/payments", exchange -> {
            exchange.getRequestBody().close();
            exchange.sendResponseHeaders(status.get(), -1);
            exchange.close();
        });
        server.start();
        try {
            TossHttpGateway gateway = new TossHttpGateway("test_sk_example",
                    "http://127.0.0.1:" + server.getAddress().getPort());
            assertThatThrownBy(() -> gateway.confirm("payment-1", "order-1", 9000, "confirm-1"))
                    .isInstanceOf(TossUnavailableException.class);
            assertThatThrownBy(() -> gateway.cancel("payment-1", "고객 주문 취소", "cancel-1"))
                    .isInstanceOf(TossUnavailableException.class);
            assertThatThrownBy(() -> gateway.findByOrderId("order-1"))
                    .isInstanceOf(TossUnavailableException.class);

            status.set(400);
            assertThatThrownBy(() -> gateway.confirm("payment-1", "order-1", 9000, "confirm-1"))
                    .isInstanceOf(TossPaymentException.class);
            assertThatThrownBy(() -> gateway.cancel("payment-1", "고객 주문 취소", "cancel-1"))
                    .isInstanceOf(TossPaymentException.class);
        } finally {
            server.stop(0);
        }
    }
}
