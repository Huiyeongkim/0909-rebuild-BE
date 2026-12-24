package com.gonggugonggu.payment;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.Map;
import java.util.Optional;

@Component
public class TossHttpGateway implements TossGateway {
    private final RestClient client;
    private final String secretKey;

    public TossHttpGateway(@Value("${TOSS_SECRET_KEY:}") String secretKey,
                           @Value("${app.toss.base-url:https://api.tosspayments.com}") String baseUrl) {
        if (!secretKey.isBlank() && !secretKey.startsWith("test_sk_")) {
            throw new IllegalArgumentException("Toss 테스트용 API 개별 연동 키만 사용할 수 있습니다.");
        }
        this.secretKey = secretKey;
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build());
        factory.setReadTimeout(Duration.ofSeconds(5));
        this.client = RestClient.builder().baseUrl(baseUrl).requestFactory(factory).build();
    }

    @Override
    public boolean configured() {
        return !secretKey.isBlank();
    }

    @Override
    public TossPayment confirm(String paymentKey, String orderId, long amount, String idempotencyKey) {
        requireTestKey();
        try {
            JsonNode response = client.post().uri("/v1/payments/confirm")
                    .header("Authorization", authorization())
                    .header("Idempotency-Key", idempotencyKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("paymentKey", paymentKey, "orderId", orderId, "amount", amount))
                    .retrieve().body(JsonNode.class);
            return payment(response);
        } catch (RestClientResponseException exception) {
            if (exception.getStatusCode().is5xxServerError()
                    || exception.getStatusCode().value() == 429) throw new TossUnavailableException();
            throw new TossPaymentException("Toss 결제 승인이 거절되었습니다.");
        } catch (ResourceAccessException exception) {
            throw new TossUnavailableException();
        } catch (RestClientException exception) {
            throw new TossUnavailableException();
        }
    }

    @Override
    public Optional<TossPayment> findByOrderId(String orderId) {
        requireTestKey();
        try {
            JsonNode response = client.get().uri("/v1/payments/orders/{orderId}", orderId)
                    .header("Authorization", authorization())
                    .retrieve().body(JsonNode.class);
            return Optional.of(payment(response));
        } catch (RestClientResponseException exception) {
            if (exception.getStatusCode().value() == 404) return Optional.empty();
            throw new TossUnavailableException();
        } catch (ResourceAccessException exception) {
            throw new TossUnavailableException();
        } catch (RestClientException exception) {
            throw new TossUnavailableException();
        }
    }

    @Override
    public TossPayment cancel(String paymentKey, String reason, String idempotencyKey) {
        requireTestKey();
        try {
            JsonNode response = client.post().uri("/v1/payments/{paymentKey}/cancel", paymentKey)
                    .header("Authorization", authorization())
                    .header("Idempotency-Key", idempotencyKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("cancelReason", reason))
                    .retrieve().body(JsonNode.class);
            return payment(response);
        } catch (RestClientResponseException exception) {
            if (exception.getStatusCode().is5xxServerError()
                    || exception.getStatusCode().value() == 429) throw new TossUnavailableException();
            throw new TossPaymentException("Toss 결제 취소가 거절되었습니다.");
        } catch (ResourceAccessException exception) {
            throw new TossUnavailableException();
        } catch (RestClientException exception) {
            throw new TossUnavailableException();
        }
    }

    private void requireTestKey() {
        if (!configured()) throw new TossUnavailableException();
    }

    private String authorization() {
        String credentials = secretKey + ":";
        return "Basic " + Base64.getEncoder().encodeToString(credentials.getBytes(StandardCharsets.UTF_8));
    }

    private TossPayment payment(JsonNode response) {
        if (response == null || !response.hasNonNull("paymentKey") || !response.hasNonNull("orderId")
                || !response.hasNonNull("totalAmount") || !response.hasNonNull("status")
                || !response.get("totalAmount").canConvertToLong()) {
            throw new TossUnavailableException();
        }
        return new TossPayment(response.get("paymentKey").asText(), response.get("orderId").asText(),
                response.get("totalAmount").asLong(), response.get("status").asText());
    }
}
