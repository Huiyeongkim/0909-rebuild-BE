package com.gonggugonggu.order;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gonggugonggu.groupbuy.repository.GroupBuyRepository;
import com.gonggugonggu.order.domain.OrderStatus;
import com.gonggugonggu.order.dto.OrderRequest;
import com.gonggugonggu.order.service.OrderCancellationService;
import com.gonggugonggu.order.service.OrderExpiryService;
import com.gonggugonggu.order.service.OrderService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Instant;
import java.sql.Timestamp;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class OrderCheckoutIntegrationTest {
    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", MYSQL::getJdbcUrl);
        properties.add("spring.datasource.username", MYSQL::getUsername);
        properties.add("spring.datasource.password", MYSQL::getPassword);
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired OrderExpiryService expiry;
    @Autowired OrderService orders;
    @Autowired OrderCancellationService cancellation;
    @Autowired GroupBuyRepository groupBuys;
    @Autowired TransactionTemplate transactions;

    @Test
    void mixedPaymentReservesPointsAndExpiresWithoutDuplicate() throws Exception {
        Client operator = client(true);
        Client buyer = client(false);
        Client other = client(false);
        long groupBuyId = openGroupBuy(operator, 10000);
        long addressId = address(buyer);
        String key = UUID.randomUUID().toString();
        String body = json.writeValueAsString(Map.of("quantity", 1, "pointAmount", 1000,
                "addressId", addressId));

        MvcResult placed = mvc.perform(post("/group-buys/{id}/orders", groupBuyId)
                        .session(buyer.session()).header("X-CSRF-TOKEN", buyer.token())
                        .header("X-Idempotency-Key", key).contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PAYMENT_PENDING"))
                .andExpect(jsonPath("$.tossAmount").value(9000)).andReturn();
        long orderId = id(placed);
        String confirmation = json.writeValueAsString(Map.of("paymentKey", "fake-payment",
                "tossOrderId", json.readTree(placed.getResponse().getContentAsString())
                        .get("tossOrderId").asText(), "amount", 9000));
        mvc.perform(post("/orders/{id}/toss-confirmation", orderId).session(buyer.session())
                        .contentType(MediaType.APPLICATION_JSON).content(confirmation))
                .andExpect(status().isForbidden());
        mvc.perform(post("/orders/{id}/toss-confirmation", orderId).session(buyer.session())
                        .header("X-CSRF-TOKEN", buyer.token())
                        .contentType(MediaType.APPLICATION_JSON).content(confirmation))
                .andExpect(status().isServiceUnavailable());
        mvc.perform(post("/group-buys/{id}/orders", groupBuyId).session(buyer.session())
                        .header("X-CSRF-TOKEN", buyer.token()).header("X-Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(orderId));
        mvc.perform(post("/group-buys/{id}/orders", groupBuyId).session(buyer.session())
                        .header("X-CSRF-TOKEN", buyer.token()).header("X-Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("quantity", 2, "pointAmount", 1000,
                                "addressId", addressId))))
                .andExpect(status().isConflict());
        mvc.perform(get("/orders/{id}", orderId).session(other.session()))
                .andExpect(status().isNotFound());
        mvc.perform(get("/me/points").session(buyer.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.availablePoints").value(2000))
                .andExpect(jsonPath("$.reservedPoints").value(1000));

        expiry.expire(orderId, Instant.now().plusSeconds(601));
        mvc.perform(get("/orders/{id}", orderId).session(buyer.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("EXPIRED"));
        mvc.perform(get("/me/points").session(buyer.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.availablePoints").value(3000))
                .andExpect(jsonPath("$.reservedPoints").value(0));
        assertThat(jdbc.queryForObject("SELECT reserved_quantity FROM group_buys WHERE id = ?",
                Integer.class, groupBuyId)).isZero();
    }

    @Test
    void fullPointPaymentCompletesAndKeepsAddressSnapshot() throws Exception {
        Client operator = client(true);
        Client buyer = client(false);
        long groupBuyId = openGroupBuy(operator, 3000);
        long addressId = address(buyer);
        MvcResult placed = mvc.perform(post("/group-buys/{id}/orders", groupBuyId)
                        .session(buyer.session()).header("X-CSRF-TOKEN", buyer.token())
                        .header("X-Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("quantity", 1, "pointAmount", 3000,
                                "addressId", addressId))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PAID"))
                .andExpect(jsonPath("$.cancellable").value(true))
                .andExpect(jsonPath("$.tossAmount").value(0))
                .andExpect(jsonPath("$.shippingAddress.addressLine1").value("서울시 원래 주소"))
                .andReturn();
        long orderId = id(placed);
        mvc.perform(patch("/me/addresses/{id}", addressId).session(buyer.session())
                        .header("X-CSRF-TOKEN", buyer.token()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"addressLine1\":\"변경된 주소\"}"))
                .andExpect(status().isOk());
        mvc.perform(get("/orders/{id}", orderId).session(buyer.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.shippingAddress.addressLine1").value("서울시 원래 주소"));
        mvc.perform(get("/group-buys/{id}", groupBuyId))
                .andExpect(status().isOk()).andExpect(jsonPath("$.paidQuantity").value(1));
        mvc.perform(get("/me/points").session(buyer.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.balance").value(0));
        mvc.perform(get("/me/point-transactions").session(buyer.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].type").value("ORDER_SPEND"));
        mvc.perform(get("/operator/group-buys/{id}/orders", groupBuyId).session(operator.session())
                        .param("orderId", String.valueOf(orderId)).param("status", "PAID"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM flyway_schema_history "
                + "WHERE version = '8' AND success = 1", Integer.class)).isEqualTo(1);
    }

    @Test
    void paidAndTargetNotificationsArePrivateAndReadOnlyOnce() throws Exception {
        Client operator = client(true);
        Client otherOperator = client(true);
        Client buyer = client(false);
        long groupBuyId = openGroupBuy(operator, 3000);
        long addressId = address(buyer);
        String key = UUID.randomUUID().toString();
        String body = json.writeValueAsString(Map.of("quantity", 1, "pointAmount", 3000,
                "addressId", addressId));
        long orderId = id(mvc.perform(post("/group-buys/{id}/orders", groupBuyId)
                        .session(buyer.session()).header("X-CSRF-TOKEN", buyer.token())
                        .header("X-Idempotency-Key", key).contentType(MediaType.APPLICATION_JSON)
                        .content(body)).andExpect(status().isCreated()).andReturn());
        mvc.perform(post("/group-buys/{id}/orders", groupBuyId).session(buyer.session())
                        .header("X-CSRF-TOKEN", buyer.token()).header("X-Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated());

        MvcResult result = mvc.perform(get("/operator/notifications").session(operator.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(2))
                .andExpect(jsonPath("$.notifications.totalElements").value(2))
                .andReturn();
        JsonNode content = json.readTree(result.getResponse().getContentAsString())
                .get("notifications").get("content");
        assertThat(content.findValuesAsText("type")).containsExactlyInAnyOrder(
                "ORDER_PAID", "TARGET_REACHED");
        long paidNotificationId = 0;
        for (JsonNode notification : content) {
            if (notification.get("type").asText().equals("ORDER_PAID")) {
                paidNotificationId = notification.get("id").asLong();
                assertThat(notification.get("orderId").asLong()).isEqualTo(orderId);
                assertThat(notification.get("quantity").asInt()).isEqualTo(1);
            } else {
                assertThat(notification.get("paidQuantity").asInt()).isEqualTo(1);
                assertThat(notification.get("targetQuantity").asInt()).isEqualTo(1);
            }
        }
        mvc.perform(get("/operator/notifications").session(otherOperator.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.unreadCount").value(0));
        mvc.perform(get("/operator/notifications").session(buyer.session()))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/operator/notifications/{id}", paidNotificationId)
                        .session(otherOperator.session()).header("X-CSRF-TOKEN", otherOperator.token()))
                .andExpect(status().isNotFound());
        mvc.perform(patch("/operator/notifications/{id}", paidNotificationId)
                        .session(operator.session()))
                .andExpect(status().isForbidden());
        MvcResult read = mvc.perform(patch("/operator/notifications/{id}", paidNotificationId)
                        .session(operator.session()).header("X-CSRF-TOKEN", operator.token()))
                .andExpect(status().isOk()).andReturn();
        String readAt = json.readTree(read.getResponse().getContentAsString()).get("readAt").asText();
        mvc.perform(patch("/operator/notifications/{id}", paidNotificationId)
                        .session(operator.session()).header("X-CSRF-TOKEN", operator.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.readAt").value(readAt));
        mvc.perform(get("/operator/notifications").session(operator.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.unreadCount").value(1));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM operator_notifications WHERE group_buy_id = ?",
                Integer.class, groupBuyId)).isEqualTo(2);
    }

    @Test
    void pointOrderCancellationRestoresPointsAndPaidQuantityOnlyOnce() throws Exception {
        Client operator = client(true);
        Client buyer = client(false);
        Client other = client(false);
        long groupBuyId = openGroupBuy(operator, 3000);
        long addressId = address(buyer);
        long orderId = id(mvc.perform(post("/group-buys/{id}/orders", groupBuyId)
                        .session(buyer.session()).header("X-CSRF-TOKEN", buyer.token())
                        .header("X-Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("quantity", 1, "pointAmount", 3000,
                                "addressId", addressId))))
                .andExpect(status().isCreated()).andReturn());
        mvc.perform(post("/orders/{id}/cancellation", orderId).session(buyer.session()))
                .andExpect(status().isForbidden());
        mvc.perform(post("/orders/{id}/cancellation", orderId).session(other.session())
                        .header("X-CSRF-TOKEN", other.token()))
                .andExpect(status().isNotFound());
        mvc.perform(post("/orders/{id}/cancellation", orderId).session(buyer.session())
                        .header("X-CSRF-TOKEN", buyer.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.cancellationReason").value("CUSTOMER_REQUEST"))
                .andExpect(jsonPath("$.cancellationRequestedAt").isNotEmpty())
                .andExpect(jsonPath("$.cancellationCompletedAt").isNotEmpty())
                .andExpect(jsonPath("$.refundPolicyId").value("FULL_REFUND_V1"))
                .andExpect(jsonPath("$.refundPointAmount").value(3000))
                .andExpect(jsonPath("$.refundTossAmount").value(0))
                .andExpect(jsonPath("$.cancellable").value(false));
        mvc.perform(post("/orders/{id}/cancellation", orderId).session(buyer.session())
                        .header("X-CSRF-TOKEN", buyer.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.refundPolicyId").value("FULL_REFUND_V1"))
                .andExpect(jsonPath("$.refundPointAmount").value(3000))
                .andExpect(jsonPath("$.refundTossAmount").value(0));
        mvc.perform(get("/group-buys/{id}", groupBuyId))
                .andExpect(status().isOk()).andExpect(jsonPath("$.paidQuantity").value(0));
        mvc.perform(get("/me/points").session(buyer.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.balance").value(3000));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM point_transactions "
                + "WHERE event_key = ?", Integer.class, "order-refund:" + orderId)).isEqualTo(1);
    }

    @Test
    void concurrentCancellationsDecreasePaidQuantityOncePerOrder() throws Exception {
        Client operator = client(true);
        Client first = client(false);
        Client second = client(false);
        long groupBuyId = openGroupBuy(operator, 3000);
        long firstOrderId = orders.create(first.email(), groupBuyId, UUID.randomUUID().toString(),
                new OrderRequest(1, 3000L, address(first))).id();
        long secondOrderId = orders.create(second.email(), groupBuyId, UUID.randomUUID().toString(),
                new OrderRequest(1, 3000L, address(second))).id();
        CountDownLatch start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(3)) {
            var firstCancel = pool.submit(() -> {
                start.await();
                return cancellation.request(first.email(), firstOrderId).status();
            });
            var duplicate = pool.submit(() -> {
                start.await();
                return cancellation.request(first.email(), firstOrderId).status();
            });
            var secondCancel = pool.submit(() -> {
                start.await();
                return cancellation.request(second.email(), secondOrderId).status();
            });
            start.countDown();
            assertThat(firstCancel.get(10, TimeUnit.SECONDS)).isEqualTo(OrderStatus.CANCELLED);
            assertThat(duplicate.get(10, TimeUnit.SECONDS)).isEqualTo(OrderStatus.CANCELLED);
            assertThat(secondCancel.get(10, TimeUnit.SECONDS)).isEqualTo(OrderStatus.CANCELLED);
        }
        assertThat(jdbc.queryForObject("SELECT paid_quantity FROM group_buys WHERE id = ?",
                Integer.class, groupBuyId)).isZero();
        assertThat(jdbc.queryForObject("SELECT p.stock_quantity FROM products p JOIN group_buys g ON g.product_id = p.id WHERE g.id = ?",
                Integer.class, groupBuyId)).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM point_transactions WHERE event_key IN (?, ?)",
                Integer.class, "order-refund:" + firstOrderId, "order-refund:" + secondOrderId)).isEqualTo(2);
    }

    @Test
    void conditionalPaidQuantityUpdateAllowsOnlyOneCompetingDecrease() throws Exception {
        Client operator = client(true);
        Client buyer = client(false);
        long groupBuyId = openGroupBuy(operator, 3000);
        orders.create(buyer.email(), groupBuyId, UUID.randomUUID().toString(),
                new OrderRequest(1, 3000L, address(buyer)));
        CountDownLatch start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var first = pool.submit(() -> {
                start.await();
                return transactions.execute(status -> groupBuys.decreasePaidQuantityIfEnough(
                        groupBuyId, 1, Instant.now()));
            });
            var second = pool.submit(() -> {
                start.await();
                return transactions.execute(status -> groupBuys.decreasePaidQuantityIfEnough(
                        groupBuyId, 1, Instant.now()));
            });
            start.countDown();
            assertThat(first.get(10, TimeUnit.SECONDS) + second.get(10, TimeUnit.SECONDS)).isEqualTo(1);
        }
        assertThat(jdbc.queryForObject("SELECT paid_quantity FROM group_buys WHERE id = ?",
                Integer.class, groupBuyId)).isZero();
    }

    @Test
    void cancellationRollsBackWhenPaidQuantityIsInsufficient() throws Exception {
        Client operator = client(true);
        Client buyer = client(false);
        long groupBuyId = openGroupBuy(operator, 3000);
        long orderId = orders.create(buyer.email(), groupBuyId, UUID.randomUUID().toString(),
                new OrderRequest(1, 3000L, address(buyer))).id();
        jdbc.update("UPDATE group_buys SET paid_quantity = 0 WHERE id = ?", groupBuyId);

        assertThatThrownBy(() -> cancellation.request(buyer.email(), orderId))
                .isInstanceOf(IllegalStateException.class);
        assertThat(jdbc.queryForObject("SELECT status FROM orders WHERE id = ?", String.class, orderId))
                .isEqualTo("PAID");
        assertThat(jdbc.queryForObject("SELECT point_balance FROM members WHERE email = ?",
                Long.class, buyer.email())).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM point_transactions WHERE event_key = ?",
                Integer.class, "order-refund:" + orderId)).isZero();
        assertThat(jdbc.queryForObject("SELECT p.stock_quantity FROM products p JOIN group_buys g ON g.product_id = p.id WHERE g.id = ?",
                Integer.class, groupBuyId)).isEqualTo(1);
    }

    @Test
    void pendingOrderCancellationReleasesReservation() throws Exception {
        Client operator = client(true);
        Client buyer = client(false);
        long groupBuyId = openGroupBuy(operator, 10000);
        long addressId = address(buyer);
        long orderId = id(mvc.perform(post("/group-buys/{id}/orders", groupBuyId)
                        .session(buyer.session()).header("X-CSRF-TOKEN", buyer.token())
                        .header("X-Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("quantity", 1, "pointAmount", 1000,
                                "addressId", addressId))))
                .andExpect(status().isCreated()).andReturn());
        mvc.perform(post("/orders/{id}/cancellation", orderId).session(buyer.session())
                        .header("X-CSRF-TOKEN", buyer.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.refundPolicyId").value("NO_PAYMENT_V1"))
                .andExpect(jsonPath("$.refundPointAmount").value(0))
                .andExpect(jsonPath("$.refundTossAmount").value(0));
        mvc.perform(get("/me/points").session(buyer.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.reservedPoints").value(0));
        mvc.perform(get("/operator/group-buys/{id}/orders/refund-exclusions", groupBuyId)
                        .session(operator.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        assertThat(jdbc.queryForObject("SELECT reserved_quantity FROM group_buys WHERE id = ?",
                Integer.class, groupBuyId)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM point_transactions "
                + "WHERE event_key = ?", Integer.class, "order-refund:" + orderId)).isZero();
        cancellation.retry(orderId);
    }

    @Test
    void settlementCandidatesRequireOwnershipAndClosedReturnWindow() throws Exception {
        Client operator = client(true);
        Client otherOperator = client(true);
        Client buyer = client(false);
        long groupBuyId = openGroupBuy(operator, 1000);
        long addressId = address(buyer);
        long eligibleId = id(mvc.perform(post("/group-buys/{id}/orders", groupBuyId)
                        .session(buyer.session()).header("X-CSRF-TOKEN", buyer.token())
                        .header("X-Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("quantity", 1, "pointAmount", 1000,
                                "addressId", addressId))))
                .andExpect(status().isCreated()).andReturn());
        long withinReturnWindowId = id(mvc.perform(post("/group-buys/{id}/orders", groupBuyId)
                        .session(buyer.session()).header("X-CSRF-TOKEN", buyer.token())
                        .header("X-Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("quantity", 1, "pointAmount", 1000,
                                "addressId", addressId))))
                .andExpect(status().isCreated()).andReturn());
        jdbc.update("UPDATE group_buys SET status = 'SUCCEEDED' WHERE id = ?", groupBuyId);
        jdbc.update("UPDATE orders SET shipment_status = 'DELIVERED', delivered_at = ? WHERE id = ?",
                Timestamp.from(Instant.now().minusSeconds(15L * 24 * 60 * 60)), eligibleId);
        jdbc.update("UPDATE orders SET shipment_status = 'DELIVERED', delivered_at = ? WHERE id = ?",
                Timestamp.from(Instant.now().minusSeconds(13L * 24 * 60 * 60)), withinReturnWindowId);

        String path = "/operator/group-buys/" + groupBuyId + "/orders/settlement-candidates";
        mvc.perform(get(path).session(buyer.session())).andExpect(status().isForbidden());
        mvc.perform(get(path).session(otherOperator.session())).andExpect(status().isNotFound());
        mvc.perform(get(path).session(operator.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].orderId").value(eligibleId))
                .andExpect(jsonPath("$.content[0].grossOrderAmount").value(1000))
                .andExpect(jsonPath("$.content[0].pointAmount").value(1000))
                .andExpect(jsonPath("$.content[0].tossAmount").value(0))
                .andExpect(jsonPath("$.content[0].platformFeeRatePercent").value(5))
                .andExpect(jsonPath("$.content[0].platformFeeAmount").value(50))
                .andExpect(jsonPath("$.content[0].estimatedSellerAmount").value(950));
        jdbc.update("UPDATE orders SET return_status = 'REQUESTED' WHERE id = ?", eligibleId);
        mvc.perform(get(path).session(operator.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void approvedReturnRecordsFullRefundAfterCompletion() throws Exception {
        Client operator = client(true);
        Client otherOperator = client(true);
        Client buyer = client(false);
        long groupBuyId = openGroupBuy(operator, 3000);
        long orderId = id(mvc.perform(post("/group-buys/{id}/orders", groupBuyId)
                        .session(buyer.session()).header("X-CSRF-TOKEN", buyer.token())
                        .header("X-Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("quantity", 1, "pointAmount", 3000,
                                "addressId", address(buyer)))))
                .andExpect(status().isCreated()).andReturn());
        jdbc.update("UPDATE group_buys SET status = 'SUCCEEDED' WHERE id = ?", groupBuyId);
        jdbc.update("UPDATE orders SET shipment_status = 'IN_TRANSIT' WHERE id = ?", orderId);
        mvc.perform(post("/orders/{id}/return", orderId).session(buyer.session())
                        .header("X-CSRF-TOKEN", buyer.token()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"불량\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.returnStatus").value("REQUESTED"));
        mvc.perform(post("/operator/group-buys/{groupBuyId}/orders/{orderId}/return/approval",
                        groupBuyId, orderId).session(operator.session())
                        .header("X-CSRF-TOKEN", operator.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.returnStatus").value("REFUNDED"))
                .andExpect(jsonPath("$.cancellationReason").value("RETURN_APPROVED"))
                .andExpect(jsonPath("$.cancellationRequestedAt").isNotEmpty())
                .andExpect(jsonPath("$.cancellationCompletedAt").isNotEmpty())
                .andExpect(jsonPath("$.refundPolicyId").value("FULL_REFUND_V1"))
                .andExpect(jsonPath("$.refundPointAmount").value(3000));

        String path = "/operator/group-buys/" + groupBuyId + "/orders/refund-exclusions";
        mvc.perform(get(path).session(buyer.session())).andExpect(status().isForbidden());
        mvc.perform(get(path).session(otherOperator.session())).andExpect(status().isNotFound());
        mvc.perform(get(path).session(operator.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].orderId").value(orderId))
                .andExpect(jsonPath("$.content[0].cancellationReason").value("RETURN_APPROVED"))
                .andExpect(jsonPath("$.content[0].cancellationCompletedAt").isNotEmpty())
                .andExpect(jsonPath("$.content[0].refundPointAmount").value(3000))
                .andExpect(jsonPath("$.content[0].refundTossAmount").value(0))
                .andExpect(jsonPath("$.content[0].totalRefundAmount").value(3000));
        mvc.perform(get(path).session(operator.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void returnHttpRequiresOwnerOperatorAndValidReasons() throws Exception {
        Client operator = client(true);
        Client otherOperator = client(true);
        Client buyer = client(false);
        Client otherBuyer = client(false);
        long groupBuyId = openGroupBuy(operator, 3000);
        long orderId = id(mvc.perform(post("/group-buys/{id}/orders", groupBuyId)
                        .session(buyer.session()).header("X-CSRF-TOKEN", buyer.token())
                        .header("X-Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("quantity", 1, "pointAmount", 3000,
                                "addressId", address(buyer)))))
                .andExpect(status().isCreated()).andReturn());
        jdbc.update("UPDATE group_buys SET status = 'SUCCEEDED' WHERE id = ?", groupBuyId);
        jdbc.update("UPDATE orders SET shipment_status = 'IN_TRANSIT' WHERE id = ?", orderId);
        String path = "/orders/" + orderId + "/return";
        mvc.perform(post(path).session(buyer.session()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"불량\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(post(path).session(otherBuyer.session()).header("X-CSRF-TOKEN", otherBuyer.token())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"불량\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(post(path).session(buyer.session()).header("X-CSRF-TOKEN", buyer.token())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"   \"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post(path).session(buyer.session()).header("X-CSRF-TOKEN", buyer.token())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"불량\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.returnStatus").value("REQUESTED"));
        mvc.perform(get("/operator/group-buys/{id}/orders/refund-exclusions", groupBuyId)
                        .session(operator.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(post(path).session(buyer.session()).header("X-CSRF-TOKEN", buyer.token())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"또 요청\"}"))
                .andExpect(status().isConflict());
        String rejectPath = "/operator/group-buys/" + groupBuyId + "/orders/" + orderId
                + "/return/rejection";
        mvc.perform(post(rejectPath).session(buyer.session()).header("X-CSRF-TOKEN", buyer.token())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"사유\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(post(rejectPath).session(otherOperator.session())
                        .header("X-CSRF-TOKEN", otherOperator.token())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"사유\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(post(rejectPath).session(operator.session()).header("X-CSRF-TOKEN", operator.token())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"  \"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post(rejectPath).session(operator.session()).header("X-CSRF-TOKEN", operator.token())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"기준 미충족\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.returnStatus").value("REJECTED"))
                .andExpect(jsonPath("$.returnRejectionReason").value("기준 미충족"));
        mvc.perform(post("/operator/group-buys/{groupBuyId}/orders/{orderId}/return/approval",
                        groupBuyId, orderId).session(operator.session())
                        .header("X-CSRF-TOKEN", operator.token()))
                .andExpect(status().isConflict());
    }

    @Test
    void stockPointAddressAndCsrfRulesAreEnforced() throws Exception {
        Client operator = client(true);
        Client buyer = client(false);
        Client other = client(false);
        long groupBuyId = openGroupBuy(operator, 10000);
        long addressId = address(buyer);
        long otherAddressId = address(other);
        String path = "/group-buys/" + groupBuyId + "/orders";
        String key = UUID.randomUUID().toString();
        mvc.perform(post(path).session(buyer.session()).header("X-Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("quantity", 1, "pointAmount", 0,
                                "addressId", addressId))))
                .andExpect(status().isForbidden());
        mvc.perform(post(path).session(buyer.session()).header("X-CSRF-TOKEN", buyer.token())
                        .header("X-Idempotency-Key", key).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("quantity", 1, "pointAmount", 4000,
                                "addressId", addressId))))
                .andExpect(status().isConflict());
        mvc.perform(post(path).session(buyer.session()).header("X-CSRF-TOKEN", buyer.token())
                        .header("X-Idempotency-Key", key).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("quantity", 1, "pointAmount", 0,
                                "addressId", otherAddressId))))
                .andExpect(status().isBadRequest());
        mvc.perform(post(path).session(buyer.session()).header("X-CSRF-TOKEN", buyer.token())
                        .header("X-Idempotency-Key", key).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("quantity", 2, "pointAmount", 0,
                                "addressId", addressId))))
                .andExpect(status().isCreated());
        mvc.perform(post(path).session(other.session()).header("X-CSRF-TOKEN", other.token())
                        .header("X-Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("quantity", 1, "pointAmount", 0,
                                "addressId", otherAddressId))))
                .andExpect(status().isConflict());
        mvc.perform(get("/operator/group-buys/{id}/orders", groupBuyId).session(other.session()))
                .andExpect(status().isForbidden());
        assertThat(jdbc.queryForObject("SELECT reserved_quantity FROM group_buys WHERE id = ?",
                Integer.class, groupBuyId)).isEqualTo(2);
    }

    @Test
    void concurrentOrdersCannotReserveMoreThanMaximum() throws Exception {
        Client operator = client(true);
        Client first = client(false);
        Client second = client(false);
        long groupBuyId = openGroupBuy(operator, 10000);
        long firstAddress = address(first);
        long secondAddress = address(second);
        CountDownLatch start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var one = pool.submit(() -> placeTwo(first, groupBuyId, firstAddress, start));
            var two = pool.submit(() -> placeTwo(second, groupBuyId, secondAddress, start));
            start.countDown();
            assertThat(one.get(10, TimeUnit.SECONDS) + two.get(10, TimeUnit.SECONDS)).isEqualTo(1);
        }
        assertThat(jdbc.queryForObject("SELECT reserved_quantity FROM group_buys WHERE id = ?",
                Integer.class, groupBuyId)).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM orders WHERE group_buy_id = ?",
                Integer.class, groupBuyId)).isEqualTo(1);
    }

    @Test
    void concurrentRetryWithSameKeyCreatesOneOrder() throws Exception {
        Client operator = client(true);
        Client buyer = client(false);
        long groupBuyId = openGroupBuy(operator, 10000);
        long addressId = address(buyer);
        String key = UUID.randomUUID().toString();
        CountDownLatch start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var one = pool.submit(() -> {
                start.await();
                return orders.create(buyer.email(), groupBuyId, key, new OrderRequest(1, 1000L, addressId));
            });
            var two = pool.submit(() -> {
                start.await();
                return orders.create(buyer.email(), groupBuyId, key, new OrderRequest(1, 1000L, addressId));
            });
            start.countDown();
            assertThat(one.get(10, TimeUnit.SECONDS).id()).isEqualTo(two.get(10, TimeUnit.SECONDS).id());
        }
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM orders WHERE group_buy_id = ?",
                Integer.class, groupBuyId)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT reserved_points FROM members WHERE email = ?",
                Long.class, buyer.email())).isEqualTo(1000);
    }

    @Test
    void directCheckoutUsesSharedOrdersWithoutChangingGroupParticipation() throws Exception {
        Client operator = client(true);
        Client buyer = client(false);
        Client other = client(true);
        long groupId = openGroupBuy(operator, 1000);
        long productId = jdbc.queryForObject("SELECT product_id FROM group_buys WHERE id = ?", Long.class, groupId);
        String path = "/operator/products/" + productId + "/sale";
        String sale = "{\"salePrice\":1000,\"stockQuantity\":2,\"saleEnabled\":true}";
        mvc.perform(patch(path).session(operator.session()).contentType(MediaType.APPLICATION_JSON).content(sale))
                .andExpect(status().isForbidden());
        mvc.perform(patch(path).session(other.session()).header("X-CSRF-TOKEN", other.token())
                .contentType(MediaType.APPLICATION_JSON).content(sale)).andExpect(status().isNotFound());
        mvc.perform(patch(path).session(operator.session()).header("X-CSRF-TOKEN", operator.token())
                .contentType(MediaType.APPLICATION_JSON).content(sale)).andExpect(status().isOk());
        mvc.perform(get("/products/" + productId)).andExpect(status().isOk())
                .andExpect(jsonPath("$.salePrice").value(1000));
        long addressId = address(buyer);
        String key = UUID.randomUUID().toString();
        String body = json.writeValueAsString(Map.of("quantity", 1, "pointAmount", 1000, "addressId", addressId));
        long orderId = id(mvc.perform(post("/products/{id}/orders", productId).session(buyer.session())
                .header("X-CSRF-TOKEN", buyer.token()).header("X-Idempotency-Key", key)
                .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.orderType").value("DIRECT"))
                .andExpect(jsonPath("$.groupBuyId").isEmpty()).andExpect(jsonPath("$.productId").value(productId))
                .andExpect(jsonPath("$.shipmentStatus").value("REQUESTED")).andReturn());
        assertThat(orders.createDirect(buyer.email(), productId, key, new OrderRequest(1, 1000L, addressId)).id()).isEqualTo(orderId);
        assertThatThrownBy(() -> orders.create(buyer.email(), groupId, key, new OrderRequest(1, 1000L, addressId)))
                .isInstanceOf(IllegalStateException.class);
        mvc.perform(get("/operator/direct-orders").session(operator.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(get("/operator/direct-orders").session(other.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get("/operator/notifications").session(operator.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.notifications.content[0].productId").value(productId))
                .andExpect(jsonPath("$.notifications.content[0].groupBuyId").isEmpty());
        cancellation.request(buyer.email(), orderId);
        cancellation.request(buyer.email(), orderId);
        assertThat(jdbc.queryForObject("SELECT stock_quantity FROM products WHERE id = ?", Integer.class, productId)).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT paid_quantity FROM group_buys WHERE id = ?", Integer.class, groupId)).isZero();
        mvc.perform(get("/operator/direct-orders/refund-exclusions").session(operator.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(get("/operator/direct-orders/settlement-candidates").session(operator.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void directReservationsRejectOversellingAndReleaseExactlyOnce() throws Exception {
        Client operator = client(true);
        Client buyer = client(false);
        long groupId = openGroupBuy(operator, 10000);
        long productId = jdbc.queryForObject("SELECT product_id FROM group_buys WHERE id = ?", Long.class, groupId);
        mvc.perform(patch("/operator/products/{id}/sale", productId).session(operator.session())
                .header("X-CSRF-TOKEN", operator.token()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"salePrice\":10000,\"stockQuantity\":1,\"saleEnabled\":true}"))
                .andExpect(status().isOk());
        long addressId = address(buyer);
        var start = new CountDownLatch(1);
        java.util.List<Long> ids;
        try (var pool = Executors.newFixedThreadPool(2)) {
            java.util.concurrent.Callable<Long> attempt = () -> {
                start.await();
                try { return orders.createDirect(buyer.email(), productId, UUID.randomUUID().toString(),
                        new OrderRequest(1, 1000L, addressId)).id(); }
                catch (IllegalStateException soldOut) { return null; }
            };
            var first = pool.submit(attempt);
            var second = pool.submit(attempt);
            start.countDown();
            ids = java.util.stream.Stream.of(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS))
                    .filter(java.util.Objects::nonNull).toList();
        }
        assertThat(ids).hasSize(1);
        mvc.perform(patch("/operator/products/{id}/sale", productId).session(operator.session())
                .header("X-CSRF-TOKEN", operator.token()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"salePrice\":20000,\"stockQuantity\":0,\"saleEnabled\":false}"))
                .andExpect(status().isBadRequest());
        expiry.expire(ids.getFirst(), Instant.now().plusSeconds(601));
        expiry.expire(ids.getFirst(), Instant.now().plusSeconds(602));
        assertThat(jdbc.queryForObject("SELECT reserved_quantity FROM products WHERE id = ?", Integer.class, productId)).isZero();
        assertThat(jdbc.queryForObject("SELECT stock_quantity FROM products WHERE id = ?", Integer.class, productId)).isEqualTo(1);
        long paid = orders.createDirect(buyer.email(), productId, UUID.randomUUID().toString(),
                new OrderRequest(1, 0L, addressId)).id();
        cancellation.request(buyer.email(), paid);
        assertThat(jdbc.queryForObject("SELECT reserved_quantity FROM products WHERE id = ?", Integer.class, productId)).isZero();
    }

    @Test
    void concurrentDirectCancellationsRestoreStockOnce() throws Exception {
        Client operator = client(true);
        Client buyer = client(false);
        long groupId = openGroupBuy(operator, 1000);
        long productId = jdbc.queryForObject("SELECT product_id FROM group_buys WHERE id = ?", Long.class, groupId);
        mvc.perform(patch("/operator/products/{id}/sale", productId).session(operator.session())
                .header("X-CSRF-TOKEN", operator.token()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"salePrice\":1000,\"stockQuantity\":1,\"saleEnabled\":true}"))
                .andExpect(status().isOk());
        long orderId = orders.createDirect(buyer.email(), productId, UUID.randomUUID().toString(),
                new OrderRequest(1, 1000L, address(buyer))).id();
        var start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            java.util.concurrent.Callable<OrderStatus> cancel = () -> { start.await(); return cancellation.request(buyer.email(), orderId).status(); };
            var first = pool.submit(cancel); var second = pool.submit(cancel); start.countDown();
            assertThat(first.get(10, TimeUnit.SECONDS)).isEqualTo(OrderStatus.CANCELLED);
            assertThat(second.get(10, TimeUnit.SECONDS)).isEqualTo(OrderStatus.CANCELLED);
        }
        assertThat(jdbc.queryForObject("SELECT stock_quantity FROM products WHERE id = ?", Integer.class, productId)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM point_transactions WHERE event_key = ?", Integer.class,
                "order-refund:" + orderId)).isEqualTo(1);
    }

    @Test
    void directAndMultipleGroupBuysCompeteForTheSameLastStock() throws Exception {
        Client operator = client(true);
        Client directBuyer = client(false);
        Client groupBuyer = client(false);
        Client anotherBuyer = client(false);
        long firstGroup = openGroupBuy(operator, 1000);
        long productId = jdbc.queryForObject("SELECT product_id FROM group_buys WHERE id = ?", Long.class, firstGroup);
        long secondGroup = openGroupForProduct(operator, productId, 1000);
        mvc.perform(patch("/operator/products/{id}/sale", productId).session(operator.session())
                .header("X-CSRF-TOKEN", operator.token()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"salePrice\":1000,\"stockQuantity\":1,\"saleEnabled\":true}"))
                .andExpect(status().isOk());
        long directAddress = address(directBuyer), groupAddress = address(groupBuyer), anotherAddress = address(anotherBuyer);
        var start = new CountDownLatch(1);
        java.util.List<Long> created;
        try (var pool = Executors.newFixedThreadPool(3)) {
            var direct = pool.submit(() -> attemptSharedOrder(directBuyer, null, productId, directAddress, start));
            var first = pool.submit(() -> attemptSharedOrder(groupBuyer, firstGroup, productId, groupAddress, start));
            var second = pool.submit(() -> attemptSharedOrder(anotherBuyer, secondGroup, productId, anotherAddress, start));
            start.countDown();
            created = java.util.stream.Stream.of(direct.get(10, TimeUnit.SECONDS), first.get(10, TimeUnit.SECONDS),
                    second.get(10, TimeUnit.SECONDS)).filter(java.util.Objects::nonNull).toList();
        }
        assertThat(created).hasSize(1);
        assertThat(jdbc.queryForObject("SELECT reserved_quantity FROM products WHERE id = ?", Integer.class, productId)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT SUM(reserved_quantity) FROM group_buys WHERE product_id = ?", Integer.class, productId))
                .isEqualTo(jdbc.queryForObject("SELECT COUNT(*) FROM orders WHERE product_id = ? AND order_type = 'GROUP_BUY'", Integer.class, productId));
        mvc.perform(get("/group-buys/{id}", firstGroup)).andExpect(status().isOk())
                .andExpect(jsonPath("$.availableQuantity").value(0));
        expiry.expire(created.getFirst(), Instant.now().plusSeconds(601));
        expiry.expire(created.getFirst(), Instant.now().plusSeconds(602));
        assertThat(jdbc.queryForObject("SELECT stock_quantity FROM products WHERE id = ?", Integer.class, productId)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT reserved_quantity FROM products WHERE id = ?", Integer.class, productId)).isZero();
        assertThat(jdbc.queryForObject("SELECT SUM(reserved_quantity) FROM group_buys WHERE product_id = ?", Integer.class, productId)).isZero();
    }

    @Test
    void groupOnlySalesUseStockWithoutDirectSalePriceAndKeepTheirOwnLimit() throws Exception {
        Client operator = client(true), buyer = client(false), stranger = client(true);
        long group = openGroupBuy(operator, 1000);
        long productId = jdbc.queryForObject("SELECT product_id FROM group_buys WHERE id = ?", Long.class, group);
        String path = "/operator/products/" + productId + "/inventory";
        mvc.perform(patch(path).session(operator.session()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"stockQuantity\":5}")).andExpect(status().isForbidden());
        mvc.perform(patch(path).session(stranger.session()).header("X-CSRF-TOKEN", stranger.token())
                .contentType(MediaType.APPLICATION_JSON).content("{\"stockQuantity\":5}")).andExpect(status().isNotFound());
        mvc.perform(patch(path).session(operator.session()).header("X-CSRF-TOKEN", operator.token())
                .contentType(MediaType.APPLICATION_JSON).content("{\"stockQuantity\":5}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.salePrice").isEmpty())
                .andExpect(jsonPath("$.saleEnabled").value(false));
        long addressId = address(buyer);
        var pending = orders.create(buyer.email(), group, UUID.randomUUID().toString(), new OrderRequest(2, 0L, addressId));
        mvc.perform(patch(path).session(operator.session()).header("X-CSRF-TOKEN", operator.token())
                .contentType(MediaType.APPLICATION_JSON).content("{\"stockQuantity\":1}")).andExpect(status().isBadRequest());
        assertThatThrownBy(() -> orders.create(buyer.email(), group, UUID.randomUUID().toString(), new OrderRequest(1, 0L, addressId)))
                .isInstanceOf(IllegalStateException.class);
        mvc.perform(get("/group-buys/{id}", group)).andExpect(status().isOk()).andExpect(jsonPath("$.availableQuantity").value(0));
        cancellation.request(buyer.email(), pending.id());
        cancellation.request(buyer.email(), pending.id());
        assertThat(jdbc.queryForObject("SELECT reserved_quantity FROM products WHERE id = ?", Integer.class, productId)).isZero();
        var paid = orders.create(buyer.email(), group, UUID.randomUUID().toString(), new OrderRequest(1, 1000L, addressId));
        assertThat(jdbc.queryForObject("SELECT stock_quantity FROM products WHERE id = ?", Integer.class, productId)).isEqualTo(4);
        cancellation.request(buyer.email(), paid.id());
        cancellation.request(buyer.email(), paid.id());
        assertThat(jdbc.queryForObject("SELECT stock_quantity FROM products WHERE id = ?", Integer.class, productId)).isEqualTo(5);
        assertThat(jdbc.queryForObject("SELECT paid_quantity FROM group_buys WHERE id = ?", Integer.class, group)).isZero();
        mvc.perform(get("/group-buys/{id}", group)).andExpect(status().isOk()).andExpect(jsonPath("$.targetQuantity").value(1))
                .andExpect(jsonPath("$.maxQuantity").value(2)).andExpect(jsonPath("$.availableQuantity").value(2));
        // Updating direct-sale settings alone must not overwrite shared stock.
        mvc.perform(patch("/operator/products/{id}/sale", productId).session(operator.session())
                .header("X-CSRF-TOKEN", operator.token()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"salePrice\":1000,\"saleEnabled\":true}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.stockQuantity").value(5));
        var direct = orders.createDirect(buyer.email(), productId, UUID.randomUUID().toString(), new OrderRequest(1, 1000L, addressId));
        assertThat(jdbc.queryForObject("SELECT stock_quantity FROM products WHERE id = ?", Integer.class, productId)).isEqualTo(4);
        assertThat(jdbc.queryForObject("SELECT paid_quantity FROM group_buys WHERE id = ?", Integer.class, group)).isZero();
        cancellation.request(buyer.email(), direct.id());
    }

    private Long attemptSharedOrder(Client buyer, Long groupId, long productId, long addressId, CountDownLatch start) throws Exception {
        start.await();
        try {
            OrderRequest request = new OrderRequest(1, 0L, addressId);
            return groupId == null
                    ? orders.createDirect(buyer.email(), productId, UUID.randomUUID().toString(), request).id()
                    : orders.create(buyer.email(), groupId, UUID.randomUUID().toString(), request).id();
        } catch (IllegalStateException soldOut) {
            return null;
        }
    }

    private int placeTwo(Client buyer, long groupBuyId, long addressId, CountDownLatch start) throws Exception {
        start.await();
        try {
            orders.create(buyer.email(), groupBuyId, UUID.randomUUID().toString(),
                    new OrderRequest(2, 0L, addressId));
            return 1;
        } catch (IllegalStateException exception) {
            return 0;
        }
    }

    private long openGroupBuy(Client operator, int unitPrice) throws Exception {
        long productId = id(mvc.perform(post("/operator/products").session(operator.session())
                        .header("X-CSRF-TOKEN", operator.token()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"컵\",\"description\":\"컵 설명\",\"category\":\"생활\",\"regularPrice\":15000}"))
                .andExpect(status().isCreated()).andReturn());
        mvc.perform(patch("/operator/products/{id}/inventory", productId).session(operator.session())
                .header("X-CSRF-TOKEN", operator.token()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"stockQuantity\":2}")).andExpect(status().isOk());
        byte[] png = {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10, 1};
        mvc.perform(multipart("/operator/products/{id}/images", productId)
                        .file(new MockMultipartFile("file", "cup.png", "image/png", png))
                        .param("kind", "THUMBNAIL").session(operator.session())
                        .header("X-CSRF-TOKEN", operator.token()))
                .andExpect(status().isCreated());
        return openGroupForProduct(operator, productId, unitPrice);
    }

    private long openGroupForProduct(Client operator, long productId, int unitPrice) throws Exception {
        long groupBuyId = id(mvc.perform(post("/operator/group-buys").session(operator.session())
                        .header("X-CSRF-TOKEN", operator.token()).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("productId", productId,
                                "title", "컵 공동구매", "unitPrice", unitPrice,
                                "targetQuantity", 1, "maxQuantity", 2,
                                "startsAt", Instant.now().minusSeconds(60).toString(),
                                "endsAt", Instant.now().plusSeconds(3600).toString()))))
                .andExpect(status().isCreated()).andReturn());
        mvc.perform(post("/operator/group-buys/{id}/open", groupBuyId).session(operator.session())
                        .header("X-CSRF-TOKEN", operator.token())).andExpect(status().isOk());
        return groupBuyId;
    }

    private long address(Client buyer) throws Exception {
        return id(mvc.perform(post("/me/addresses").session(buyer.session())
                        .header("X-CSRF-TOKEN", buyer.token()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"recipientName\":\"구매자\",\"phone\":\"01012345678\","
                                + "\"postalCode\":\"12345\",\"addressLine1\":\"서울시 원래 주소\","
                                + "\"addressLine2\":\"\",\"isDefault\":true}"))
                .andExpect(status().isCreated()).andReturn());
    }

    private Client client(boolean operator) throws Exception {
        String email = "orders-" + UUID.randomUUID() + "@example.com";
        MvcResult anonymous = mvc.perform(get("/auth/csrf")).andExpect(status().isOk()).andReturn();
        MockHttpSession session = (MockHttpSession) anonymous.getRequest().getSession(false);
        JsonNode csrf = json.readTree(anonymous.getResponse().getContentAsString());
        String token = csrf.get("token").asText();
        mvc.perform(post("/auth/signup").session(session).header("X-CSRF-TOKEN", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", email, "password", "password123"))))
                .andExpect(status().isCreated());
        if (operator) jdbc.update("UPDATE members SET role = 'OPERATOR' WHERE email = ?", email);
        mvc.perform(post("/auth/login").session(session).header("X-CSRF-TOKEN", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", email, "password", "password123"))))
                .andExpect(status().isNoContent());
        MvcResult refreshed = mvc.perform(get("/auth/csrf").session(session)).andReturn();
        return new Client(session, json.readTree(refreshed.getResponse().getContentAsString())
                .get("token").asText(), email);
    }

    private long id(MvcResult result) throws Exception {
        return json.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    }

    private record Client(MockHttpSession session, String token, String email) {
    }
}
