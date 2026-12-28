package com.gonggugonggu.payment;

import com.gonggugonggu.address.domain.MemberAddress;
import com.gonggugonggu.address.repository.MemberAddressRepository;
import com.gonggugonggu.groupbuy.domain.GroupBuy;
import com.gonggugonggu.groupbuy.domain.GroupBuyStatus;
import com.gonggugonggu.groupbuy.exception.GroupBuyNotFoundException;
import com.gonggugonggu.groupbuy.repository.GroupBuyRepository;
import com.gonggugonggu.groupbuy.service.GroupBuyClosingService;
import com.gonggugonggu.member.domain.Member;
import com.gonggugonggu.member.repository.MemberRepository;
import com.gonggugonggu.notification.repository.OperatorNotificationRepository;
import com.gonggugonggu.order.domain.OrderStatus;
import com.gonggugonggu.order.domain.OrderReturnStatus;
import com.gonggugonggu.order.domain.ShipmentStatus;
import com.gonggugonggu.order.dto.OrderRequest;
import com.gonggugonggu.order.dto.OrderResponse;
import com.gonggugonggu.order.repository.OrderRepository;
import com.gonggugonggu.order.service.OrderExpiryService;
import com.gonggugonggu.order.service.OrderExpiryScheduler;
import com.gonggugonggu.order.service.OrderCancellationService;
import com.gonggugonggu.order.service.OrderCancellationScheduler;
import com.gonggugonggu.order.service.OrderRecoveryQueryService;
import com.gonggugonggu.order.service.OrderNotFoundException;
import com.gonggugonggu.order.service.OrderService;
import com.gonggugonggu.order.service.OrderReturnService;
import com.gonggugonggu.order.service.ShipmentProgressService;
import com.gonggugonggu.order.service.ShipmentProgressScheduler;
import com.gonggugonggu.product.domain.Product;
import com.gonggugonggu.product.repository.ProductRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class TossConfirmationIntegrationTest {
    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", MYSQL::getJdbcUrl);
        properties.add("spring.datasource.username", MYSQL::getUsername);
        properties.add("spring.datasource.password", MYSQL::getPassword);
    }

    @Autowired MemberRepository members;
    @Autowired ProductRepository products;
    @Autowired GroupBuyRepository groupBuys;
    @Autowired MemberAddressRepository addresses;
    @Autowired OrderRepository orders;
    @Autowired OrderService checkout;
    @Autowired TossConfirmationService confirmation;
    @Autowired OrderExpiryService expiry;
    @Autowired OrderExpiryScheduler expiryScheduler;
    @Autowired OrderCancellationService cancellation;
    @Autowired OrderCancellationScheduler cancellationScheduler;
    @Autowired OrderRecoveryQueryService recoveryQuery;
    @Autowired OrderReturnService returns;
    @Autowired GroupBuyClosingService closing;
    @Autowired ShipmentProgressService shipping;
    @Autowired ShipmentProgressScheduler shipmentScheduler;
    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mvc;
    @Autowired FakeTossGateway toss;
    @Autowired OperatorNotificationRepository notifications;

    @BeforeEach
    void reset() {
        toss.payments.clear();
        toss.confirmCalls = 0;
        toss.rateLimitedBeforeConfirm = false;
        toss.unavailableOnLookup = false;
        toss.timeoutAfterConfirm = false;
        toss.timeoutAfterCancel = false;
        toss.cancelCalls = 0;
    }

    @Test
    void confirmationValidatesAmountAndOnlySettlesOnce() {
        Pending pending = pending(1000);
        TossConfirmationRequest request = new TossConfirmationRequest("payment-1",
                pending.order().tossOrderId(), 9000L);
        assertThatThrownBy(() -> confirmation.confirm(pending.email(), pending.order().id(),
                new TossConfirmationRequest("payment-1", pending.order().tossOrderId(), 8999L)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> confirmation.confirm("other@example.com", pending.order().id(), request))
                .isInstanceOf(OrderNotFoundException.class);

        OrderResponse paid = confirmation.confirm(pending.email(), pending.order().id(), request);
        assertThat(paid.status()).isEqualTo(OrderStatus.PAID);
        assertThat(confirmation.confirm(pending.email(), pending.order().id(), request).id())
                .isEqualTo(paid.id());
        assertThat(toss.confirmCalls).isEqualTo(1);
        assertThat(members.findByEmail(pending.email()).orElseThrow().getPointBalance()).isEqualTo(2000);
        assertThat(members.findByEmail(pending.email()).orElseThrow().getReservedPoints()).isZero();
        assertThat(groupBuys.findById(pending.groupBuyId()).orElseThrow().getPaidQuantity()).isEqualTo(1);
        assertThat(groupBuys.findById(pending.groupBuyId()).orElseThrow().getReservedQuantity()).isZero();
        assertThat(notifications.existsByEventKey("ORDER_PAID-" + paid.id())).isTrue();
        assertThat(notifications.existsByEventKey("TARGET_REACHED-" + pending.groupBuyId())).isTrue();
    }

    @Test
    void retryRecoversRemoteSuccessAfterLostResponse() {
        Pending pending = pending(1000);
        TossConfirmationRequest request = new TossConfirmationRequest("payment-timeout",
                pending.order().tossOrderId(), 9000L);
        toss.timeoutAfterConfirm = true;
        assertThatThrownBy(() -> confirmation.confirm(pending.email(), pending.order().id(), request))
                .isInstanceOf(TossUnavailableException.class);
        toss.timeoutAfterConfirm = false;
        assertThat(confirmation.confirm(pending.email(), pending.order().id(), request).status())
                .isEqualTo(OrderStatus.PAID);
        assertThat(toss.confirmCalls).isEqualTo(1);
    }

    @Test
    void rateLimitedConfirmationPreservesPendingOrderAndReconcilesRemoteSuccess() {
        Pending pending = pending(1000);
        TossConfirmationRequest request = new TossConfirmationRequest("payment-rate-limited",
                pending.order().tossOrderId(), 9000L);
        toss.rateLimitedBeforeConfirm = true;

        assertThatThrownBy(() -> confirmation.confirm(pending.email(), pending.order().id(), request))
                .isInstanceOf(TossUnavailableException.class);
        assertThat(orders.findById(pending.order().id()).orElseThrow().getStatus())
                .isEqualTo(OrderStatus.PAYMENT_PENDING);
        assertThat(groupBuys.findById(pending.groupBuyId()).orElseThrow().getReservedQuantity())
                .isEqualTo(1);
        assertThat(members.findByEmail(pending.email()).orElseThrow().getReservedPoints())
                .isEqualTo(1000);

        toss.rateLimitedBeforeConfirm = false;
        toss.payments.put(pending.order().tossOrderId(),
                new TossPayment(request.paymentKey(), request.tossOrderId(), request.amount(), "DONE"));
        assertThat(confirmation.confirm(pending.email(), pending.order().id(), request).status())
                .isEqualTo(OrderStatus.PAID);
        assertThat(toss.confirmCalls).isEqualTo(1);
        assertThat(notifications.existsByEventKey("ORDER_PAID-" + pending.order().id())).isTrue();
    }

    @Test
    void tossCancellationRetriesAfterLostResponseAndRefundsPointsOnce() {
        Pending pending = pending(1000);
        TossConfirmationRequest request = new TossConfirmationRequest("payment-cancel",
                pending.order().tossOrderId(), 9000L);
        confirmation.confirm(pending.email(), pending.order().id(), request);

        OrderResponse accepted = cancellation.request(pending.email(), pending.order().id());
        assertThat(accepted.status()).isEqualTo(OrderStatus.CANCEL_REQUESTED);
        assertThat(groupBuys.findById(pending.groupBuyId()).orElseThrow().getPaidQuantity()).isZero();
        assertThat(members.findByEmail(pending.email()).orElseThrow().getPointBalance()).isEqualTo(2000);
        toss.timeoutAfterCancel = true;
        assertThatThrownBy(() -> cancellation.retry(pending.order().id()))
                .isInstanceOf(TossUnavailableException.class);
        assertThat(orders.findById(pending.order().id()).orElseThrow().getStatus())
                .isEqualTo(OrderStatus.CANCEL_REQUESTED);
        toss.timeoutAfterCancel = false;
        cancellation.retry(pending.order().id());
        cancellation.retry(pending.order().id());
        assertThat(orders.findById(pending.order().id()).orElseThrow().getStatus())
                .isEqualTo(OrderStatus.CANCELLED);
        assertThat(members.findByEmail(pending.email()).orElseThrow().getPointBalance()).isEqualTo(3000);
        assertThat(toss.cancelCalls).isEqualTo(1);
        assertThat(cancellation.request(pending.email(), pending.order().id()).status())
                .isEqualTo(OrderStatus.CANCELLED);
    }

    @Test
    void failedCancellationMovesBehindOtherDueOrdersAndRecoversWithoutDoubleRefund() {
        Pending first = pending(1000);
        confirmation.confirm(first.email(), first.order().id(), new TossConfirmationRequest(
                "payment-recovery-first", first.order().tossOrderId(), 9000L));
        cancellation.request(first.email(), first.order().id());
        toss.timeoutAfterCancel = true;
        cancellationScheduler.retryCancellations();

        var failed = orders.findById(first.order().id()).orElseThrow();
        assertThat(failed.getRecoveryAttempts()).isEqualTo(1);
        assertThat(failed.getRecoveryErrorCode()).isEqualTo("REMOTE_UNAVAILABLE");
        assertThat(failed.getNextRecoveryAttemptAt()).isAfter(Instant.now());
        assertThat(failed.getNextRecoveryAttemptAt()).isBefore(Instant.now().plusSeconds(40));

        Pending second = pending(1000);
        confirmation.confirm(second.email(), second.order().id(), new TossConfirmationRequest(
                "payment-recovery-second", second.order().tossOrderId(), 9000L));
        cancellation.request(second.email(), second.order().id());
        toss.timeoutAfterCancel = false;
        cancellationScheduler.retryCancellations();
        assertThat(orders.findById(second.order().id()).orElseThrow().getStatus())
                .isEqualTo(OrderStatus.CANCELLED);
        assertThat(orders.findById(first.order().id()).orElseThrow().getStatus())
                .isEqualTo(OrderStatus.CANCEL_REQUESTED);

        jdbc.update("UPDATE orders SET next_recovery_attempt_at = ? WHERE id = ?",
                java.sql.Timestamp.from(Instant.now().minusSeconds(86400)), first.order().id());
        cancellationScheduler.retryCancellations();
        cancellationScheduler.retryCancellations();
        assertThat(orders.findById(first.order().id()).orElseThrow().getStatus())
                .isEqualTo(OrderStatus.CANCELLED);
        assertThat(members.findByEmail(first.email()).orElseThrow().getPointBalance()).isEqualTo(3000);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM point_transactions WHERE event_key = ?",
                Integer.class, "order-refund:" + first.order().id())).isEqualTo(1);
    }

    @Test
    void failedExpiryLookupIsVisibleThenReconcilesRemotePayment() {
        Pending pending = pending(1000);
        jdbc.update("UPDATE orders SET payment_expires_at = ?, recovery_started_at = ?, "
                        + "next_recovery_attempt_at = ? WHERE id = ?",
                java.sql.Timestamp.from(Instant.now().minusSeconds(86400)),
                java.sql.Timestamp.from(Instant.now().minusSeconds(86400)),
                java.sql.Timestamp.from(Instant.now().minusSeconds(86400)), pending.order().id());
        toss.unavailableOnLookup = true;
        expiryScheduler.expirePendingOrders();
        var failed = orders.findById(pending.order().id()).orElseThrow();
        assertThat(failed.getStatus()).isEqualTo(OrderStatus.PAYMENT_PENDING);
        assertThat(failed.getRecoveryAttempts()).isEqualTo(1);
        assertThat(recoveryQuery.unresolved(0, 20).getContent()).anyMatch(
                entry -> entry.orderId().equals(pending.order().id())
                        && "REMOTE_UNAVAILABLE".equals(entry.recoveryErrorCode())
                        && entry.reviewRequired());

        toss.unavailableOnLookup = false;
        toss.payments.put(pending.order().tossOrderId(), new TossPayment(
                "payment-expiry-recovery", pending.order().tossOrderId(), 9000L, "DONE"));
        jdbc.update("UPDATE orders SET next_recovery_attempt_at = ? WHERE id = ?",
                java.sql.Timestamp.from(Instant.now().minusSeconds(86400)), pending.order().id());
        expiryScheduler.expirePendingOrders();
        assertThat(orders.findById(pending.order().id()).orElseThrow().getStatus())
                .isEqualTo(OrderStatus.PAID);
        assertThat(recoveryQuery.unresolved(0, 20).getContent()).noneMatch(
                entry -> entry.orderId().equals(pending.order().id()));
    }

    @Test
    void onlyAdminCanSeeUnresolvedOrdersWithoutBuyerDetails() throws Exception {
        Pending pending = pending(1000);
        jdbc.update("UPDATE orders SET payment_expires_at = ? WHERE id = ?",
                java.sql.Timestamp.from(Instant.now().minusSeconds(86400)), pending.order().id());
        mvc.perform(get("/admin/order-recovery"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/admin/order-recovery").with(user("member").roles("MEMBER")))
                .andExpect(status().isForbidden());
        var result = mvc.perform(get("/admin/order-recovery").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.orderId == " + pending.order().id() + ")]").exists())
                .andReturn();
        assertThat(result.getResponse().getContentAsString()).doesNotContain(pending.email(), "paymentKey",
                "shippingAddress");
        mvc.perform(get("/admin/order-recovery?size=51").with(user("admin").roles("ADMIN")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void pendingOrderDoesNotReleaseReservationForUnexpectedRemoteChargeState() {
        Pending pending = pending(1000);
        toss.payments.put(pending.order().tossOrderId(),
                new TossPayment("payment-unknown", pending.order().tossOrderId(),
                        9000L, "PARTIAL_CANCELED"));
        assertThatThrownBy(() -> cancellation.request(pending.email(), pending.order().id()))
                .isInstanceOf(TossPaymentException.class);
        assertThat(orders.findById(pending.order().id()).orElseThrow().getStatus())
                .isEqualTo(OrderStatus.PAYMENT_PENDING);
        assertThat(groupBuys.findById(pending.groupBuyId()).orElseThrow().getReservedQuantity())
                .isEqualTo(1);
        assertThat(members.findByEmail(pending.email()).orElseThrow().getReservedPoints())
                .isEqualTo(1000);
    }

    @Test
    void pendingOrderDoesNotReleaseReservationForMismatchedRemoteAmount() {
        Pending pending = pending(1000);
        toss.payments.put(pending.order().tossOrderId(),
                new TossPayment("payment-wrong", pending.order().tossOrderId(), 8000L, "CANCELED"));
        assertThatThrownBy(() -> cancellation.request(pending.email(), pending.order().id()))
                .isInstanceOf(TossPaymentException.class);
        assertThat(orders.findById(pending.order().id()).orElseThrow().getStatus())
                .isEqualTo(OrderStatus.PAYMENT_PENDING);
        assertThat(groupBuys.findById(pending.groupBuyId()).orElseThrow().getReservedQuantity())
                .isEqualTo(1);
    }

    @Test
    void expiryReconcilesRemotePaymentBeforeReleasingReservation() {
        Pending pending = pending(1000);
        toss.payments.put(pending.order().tossOrderId(),
                new TossPayment("payment-recovered", pending.order().tossOrderId(), 9000L, "DONE"));
        expiry.expire(pending.order().id(), Instant.now().plusSeconds(601));
        assertThat(orders.findById(pending.order().id()).orElseThrow().getStatus())
                .isEqualTo(OrderStatus.PAID);
        assertThat(groupBuys.findById(pending.groupBuyId()).orElseThrow().getPaidQuantity()).isEqualTo(1);
        assertThat(toss.confirmCalls).isZero();
        Product stock = products.findById(pending.order().productId()).orElseThrow();
        assertThat(stock.getStockQuantity()).isEqualTo(1);
        assertThat(stock.getReservedQuantity()).isZero();
    }

    @Test
    void closingWaitsForPendingPaymentThenSucceedsOnlyOnce() {
        Pending pending = pending(1000);
        Instant afterEnd = Instant.now().plusSeconds(3601);
        closing.process(pending.groupBuyId(), afterEnd);
        assertThat(groupBuys.findById(pending.groupBuyId()).orElseThrow().getStatus())
                .isEqualTo(GroupBuyStatus.CLOSING);
        confirmation.confirm(pending.email(), pending.order().id(),
                new TossConfirmationRequest("payment-close", pending.order().tossOrderId(), 9000L));
        closing.process(pending.groupBuyId(), afterEnd);
        closing.process(pending.groupBuyId(), afterEnd);
        GroupBuy result = groupBuys.findById(pending.groupBuyId()).orElseThrow();
        assertThat(result.getStatus()).isEqualTo(GroupBuyStatus.SUCCEEDED);
        assertThat(result.getFinalPaidQuantity()).isEqualTo(1);
        assertThat(result.getPaidQuantity()).isEqualTo(1);
    }

    @Test
    void failedGroupBuyPreservesFinalQuantityAndCancelsPaidOrder() {
        Pending pending = pending(1000, 2);
        confirmation.confirm(pending.email(), pending.order().id(),
                new TossConfirmationRequest("payment-failed", pending.order().tossOrderId(), 9000L));
        Instant afterEnd = Instant.now().plusSeconds(3601);
        closing.process(pending.groupBuyId(), afterEnd);
        GroupBuy failed = groupBuys.findById(pending.groupBuyId()).orElseThrow();
        assertThat(failed.getStatus()).isEqualTo(GroupBuyStatus.FAILED);
        assertThat(failed.getFinalPaidQuantity()).isEqualTo(1);
        cancellation.cancelFailed(pending.order().id());
        assertThat(orders.findById(pending.order().id()).orElseThrow().getStatus())
                .isEqualTo(OrderStatus.CANCEL_REQUESTED);
        cancellation.retry(pending.order().id());
        cancellation.cancelFailed(pending.order().id());
        assertThat(orders.findById(pending.order().id()).orElseThrow().getStatus())
                .isEqualTo(OrderStatus.CANCELLED);
        assertThat(groupBuys.findById(pending.groupBuyId()).orElseThrow().getFinalPaidQuantity())
                .isEqualTo(1);
        assertThat(orders.findById(pending.order().id()).orElseThrow().getShipmentStatus()).isNull();
        Product stock = products.findById(pending.order().productId()).orElseThrow();
        assertThat(stock.getStockQuantity()).isEqualTo(2);
        assertThat(stock.getReservedQuantity()).isZero();
    }

    @Test
    void successfulGroupBuyAdvancesShipmentAfterEachThirtySecondInterval() {
        Pending pending = pending(1000);
        confirmation.confirm(pending.email(), pending.order().id(),
                new TossConfirmationRequest("payment-shipping", pending.order().tossOrderId(), 9000L));
        Instant afterEnd = Instant.now().truncatedTo(ChronoUnit.MICROS).plusSeconds(3601);
        closing.process(pending.groupBuyId(), afterEnd);

        OrderResponse requested = checkout.getMine(pending.email(), pending.order().id());
        assertThat(requested.shipmentStatus()).isEqualTo(ShipmentStatus.REQUESTED);
        assertThat(requested.nextShipmentTransitionAt()).isEqualTo(afterEnd.plusSeconds(30));
        assertThat(requested.cancellable()).isTrue();

        shipping.advance(pending.order().id(), afterEnd.plusSeconds(29));
        assertThat(orders.findById(pending.order().id()).orElseThrow().getShipmentStatus())
                .isEqualTo(ShipmentStatus.REQUESTED);
        shipping.advance(pending.order().id(), afterEnd.plusSeconds(30));
        assertThat(orders.findById(pending.order().id()).orElseThrow().getShipmentStatus())
                .isEqualTo(ShipmentStatus.IN_TRANSIT);
        assertThat(members.findByEmail(pending.email()).orElseThrow().getPointBalance()).isEqualTo(2000);
        assertThat(checkout.getMine(pending.email(), pending.order().id()).cancellable()).isFalse();
        shipping.advance(pending.order().id(), afterEnd.plusSeconds(60));
        shipping.advance(pending.order().id(), afterEnd.plusSeconds(61));
        OrderResponse delivered = checkout.getMine(pending.email(), pending.order().id());
        assertThat(delivered.shipmentStatus()).isEqualTo(ShipmentStatus.DELIVERED);
        assertThat(delivered.nextShipmentTransitionAt()).isNull();
        assertThat(members.findByEmail(pending.email()).orElseThrow().getPointBalance()).isEqualTo(2090);
        assertThat(jdbc.queryForObject("SELECT amount FROM point_transactions WHERE event_key = ?",
                Long.class, "purchase-reward:" + pending.order().id())).isEqualTo(90);
    }

    @Test
    void cancellationDuringRequestedShipmentStopsTransitions() {
        Pending pending = pending(1000);
        confirmation.confirm(pending.email(), pending.order().id(),
                new TossConfirmationRequest("payment-shipping-cancel", pending.order().tossOrderId(), 9000L));
        Instant afterEnd = Instant.now().plusSeconds(3601);
        closing.process(pending.groupBuyId(), afterEnd);

        OrderResponse accepted = cancellation.request(pending.email(), pending.order().id());
        assertThat(accepted.shipmentStatus()).isEqualTo(ShipmentStatus.CANCELLED);
        assertThat(accepted.nextShipmentTransitionAt()).isNull();
        shipping.advance(pending.order().id(), afterEnd.plusSeconds(61));
        cancellation.retry(pending.order().id());
        assertThat(orders.findById(pending.order().id()).orElseThrow().getShipmentStatus())
                .isEqualTo(ShipmentStatus.CANCELLED);
        assertThat(orders.findById(pending.order().id()).orElseThrow().getStatus())
                .isEqualTo(OrderStatus.CANCELLED);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM point_transactions WHERE event_key = ?",
                Long.class, "purchase-reward:" + pending.order().id())).isZero();
    }

    @Test
    void schedulerResumesOverdueShipmentFromPersistedDueTime() {
        Pending pending = pending(1000);
        confirmation.confirm(pending.email(), pending.order().id(),
                new TossConfirmationRequest("payment-shipping-restart", pending.order().tossOrderId(), 9000L));
        closing.process(pending.groupBuyId(), Instant.now().plusSeconds(3601));
        jdbc.update("UPDATE orders SET next_shipment_transition_at = '2000-01-01 00:00:00' WHERE id = ?",
                pending.order().id());

        shipmentScheduler.advanceDueShipments();
        assertThat(orders.findById(pending.order().id()).orElseThrow().getShipmentStatus())
                .isEqualTo(ShipmentStatus.IN_TRANSIT);
        shipmentScheduler.advanceDueShipments();
        shipmentScheduler.advanceDueShipments();
        assertThat(orders.findById(pending.order().id()).orElseThrow().getShipmentStatus())
                .isEqualTo(ShipmentStatus.DELIVERED);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM point_transactions WHERE event_key = ?",
                Long.class, "purchase-reward:" + pending.order().id())).isEqualTo(1);
    }

    @Test
    void pointOnlyPurchaseDoesNotReceivePurchaseReward() {
        Pending pending = pending(3000, 1, 3000);
        assertThat(pending.order().status()).isEqualTo(OrderStatus.PAID);
        Instant afterEnd = Instant.now().plusSeconds(3601);
        closing.process(pending.groupBuyId(), afterEnd);
        shipping.advance(pending.order().id(), afterEnd.plusSeconds(30));
        shipping.advance(pending.order().id(), afterEnd.plusSeconds(60));
        shipping.advance(pending.order().id(), afterEnd.plusSeconds(61));

        assertThat(orders.findById(pending.order().id()).orElseThrow().getShipmentStatus())
                .isEqualTo(ShipmentStatus.DELIVERED);
        assertThat(members.findByEmail(pending.email()).orElseThrow().getPointBalance()).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM point_transactions WHERE event_key = ?",
                Long.class, "purchase-reward:" + pending.order().id())).isZero();
    }

    @Test
    void deliveredMixedPaymentReturnRefundsAndReversesEarnedPointsOnlyOnce() {
        Pending pending = pending(1000);
        confirmation.confirm(pending.email(), pending.order().id(),
                new TossConfirmationRequest("payment-return", pending.order().tossOrderId(), 9000L));
        Instant afterEnd = Instant.now().truncatedTo(ChronoUnit.MICROS).plusSeconds(3601);
        closing.process(pending.groupBuyId(), afterEnd);
        shipping.advance(pending.order().id(), afterEnd.plusSeconds(31));
        shipping.advance(pending.order().id(), afterEnd.plusSeconds(61));
        assertThat(members.findByEmail(pending.email()).orElseThrow().getPointBalance()).isEqualTo(2090);

        Long orderId = pending.order().id();
        String operatorEmail = operatorEmail(pending.groupBuyId());
        assertThat(returns.request(pending.email(), orderId, "  상품 불량  ").returnStatus())
                .isEqualTo(OrderReturnStatus.REQUESTED);
        assertThatThrownBy(() -> returns.request(pending.email(), orderId, "다시 요청"))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> returns.approve("other@example.com", pending.groupBuyId(), orderId))
                .isInstanceOf(GroupBuyNotFoundException.class);
        assertThat(returns.approve(operatorEmail, pending.groupBuyId(), orderId).returnStatus())
                .isEqualTo(OrderReturnStatus.REFUND_PENDING);
        assertThat(groupBuys.findById(pending.groupBuyId()).orElseThrow().getPaidQuantity()).isZero();
        assertThat(members.findByEmail(pending.email()).orElseThrow().getPointBalance()).isEqualTo(2090);
        toss.timeoutAfterCancel = true;
        assertThatThrownBy(() -> cancellation.retry(orderId)).isInstanceOf(TossUnavailableException.class);
        assertThat(checkout.getMine(pending.email(), orderId).returnStatus())
                .isEqualTo(OrderReturnStatus.REFUND_PENDING);
        assertThat(members.findByEmail(pending.email()).orElseThrow().getPointBalance()).isEqualTo(2090);
        toss.timeoutAfterCancel = false;
        cancellation.retry(orderId);
        cancellation.retry(orderId);
        OrderResponse refunded = checkout.getMine(pending.email(), orderId);
        assertThat(refunded.returnStatus()).isEqualTo(OrderReturnStatus.REFUNDED);
        assertThat(refunded.shipmentStatus()).isEqualTo(ShipmentStatus.RETURNED);
        assertThat(refunded.status()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(members.findByEmail(pending.email()).orElseThrow().getPointBalance()).isEqualTo(3000);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM point_transactions WHERE event_key = ?",
                Long.class, "order-refund:" + orderId)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT amount FROM point_transactions WHERE event_key = ?",
                Long.class, "purchase-reward-reversal:" + orderId)).isEqualTo(-90);
        assertThat(toss.cancelCalls).isEqualTo(1);
        Product stock = products.findById(pending.order().productId()).orElseThrow();
        assertThat(stock.getStockQuantity()).isEqualTo(2);
        assertThat(stock.getReservedQuantity()).isZero();
    }

    @Test
    void rejectedReturnCannotBeRequestedAgainAndDeliveredDeadlineIsEnforced() {
        Pending pending = pending(3000, 1, 3000);
        Instant afterEnd = Instant.now().truncatedTo(ChronoUnit.MICROS).plusSeconds(3601);
        closing.process(pending.groupBuyId(), afterEnd);
        shipping.advance(pending.order().id(), afterEnd.plusSeconds(31));
        String operatorEmail = operatorEmail(pending.groupBuyId());
        returns.request(pending.email(), pending.order().id(), "크기가 다름");
        shipping.advance(pending.order().id(), afterEnd.plusSeconds(61));
        assertThat(returns.reject(operatorEmail, pending.groupBuyId(), pending.order().id(),
                "  반품 기준 미충족  ").returnRejectionReason()).isEqualTo("반품 기준 미충족");
        assertThatThrownBy(() -> returns.request(pending.email(), pending.order().id(), "재요청"))
                .isInstanceOf(IllegalStateException.class);
        assertThat(members.findByEmail(pending.email()).orElseThrow().getPointBalance()).isZero();

        Pending expired = pending(3000, 1, 3000);
        Instant end = Instant.now().truncatedTo(ChronoUnit.MICROS).plusSeconds(3601);
        closing.process(expired.groupBuyId(), end);
        shipping.advance(expired.order().id(), end.plusSeconds(31));
        shipping.advance(expired.order().id(), end.plusSeconds(61));
        jdbc.update("UPDATE orders SET delivered_at = ? WHERE id = ?",
                java.sql.Timestamp.from(Instant.now().minusSeconds(15L * 24 * 60 * 60)), expired.order().id());
        assertThatThrownBy(() -> returns.request(expired.email(), expired.order().id(), "늦은 요청"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void pointOnlyReturnRefundsImmediately() {
        Pending pending = pending(3000, 1, 3000);
        Instant afterEnd = Instant.now().truncatedTo(ChronoUnit.MICROS).plusSeconds(3601);
        closing.process(pending.groupBuyId(), afterEnd);
        shipping.advance(pending.order().id(), afterEnd.plusSeconds(31));
        returns.request(pending.email(), pending.order().id(), "상품 불량");
        String operatorEmail = operatorEmail(pending.groupBuyId());
        OrderResponse refunded = returns.approve(operatorEmail, pending.groupBuyId(), pending.order().id());
        assertThat(refunded.returnStatus()).isEqualTo(OrderReturnStatus.REFUNDED);
        assertThat(refunded.shipmentStatus()).isEqualTo(ShipmentStatus.RETURNED);
        assertThat(members.findByEmail(pending.email()).orElseThrow().getPointBalance()).isEqualTo(3000);
        shipping.advance(pending.order().id(), afterEnd.plusSeconds(61));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM point_transactions WHERE event_key = ?",
                Long.class, "order-refund:" + pending.order().id())).isEqualTo(1);
    }

    @Test
    void directPaymentRecoveryShipsOnceAndCancellationRestoresBeforeRefund() {
        Pending pending = pending(1000, 1, 10000, true);
        var request = new TossConfirmationRequest("direct-timeout", pending.order().tossOrderId(), 9000L);
        Product paused = products.findById(pending.order().productId()).orElseThrow();
        paused.configureSale(12000, 2, false, true, Instant.now());
        products.saveAndFlush(paused);
        toss.timeoutAfterConfirm = true;
        assertThatThrownBy(() -> confirmation.confirm(pending.email(), pending.order().id(), request))
                .isInstanceOf(TossUnavailableException.class);
        toss.timeoutAfterConfirm = false;
        expiry.expire(pending.order().id(), Instant.now().plusSeconds(601));
        OrderResponse paid = confirmation.confirm(pending.email(), pending.order().id(), request);
        assertThat(paid.shipmentStatus()).isEqualTo(ShipmentStatus.REQUESTED);
        assertThat(paid.groupBuyId()).isNull();
        assertThat(paid.unitPrice()).isEqualTo(10000);
        assertThat(toss.confirmCalls).isEqualTo(1);
        assertThat(products.findById(paid.productId()).orElseThrow().getStockQuantity()).isEqualTo(1);
        assertThat(groupBuys.findById(pending.groupBuyId()).orElseThrow().getPaidQuantity()).isZero();
        cancellation.request(pending.email(), paid.id());
        assertThat(products.findById(paid.productId()).orElseThrow().getStockQuantity()).isEqualTo(2);
        assertThat(checkout.getMine(pending.email(), paid.id()).shipmentStatus()).isEqualTo(ShipmentStatus.CANCELLED);
        toss.timeoutAfterCancel = true;
        assertThatThrownBy(() -> cancellation.retry(paid.id())).isInstanceOf(TossUnavailableException.class);
        toss.timeoutAfterCancel = false;
        cancellation.retry(paid.id());
        cancellation.retry(paid.id());
        assertThat(checkout.getMine(pending.email(), paid.id()).status()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(products.findById(paid.productId()).orElseThrow().getStockQuantity()).isEqualTo(2);
        assertThat(members.findByEmail(pending.email()).orElseThrow().getPointBalance()).isEqualTo(3000);
        assertThat(toss.cancelCalls).isEqualTo(1);
    }

    @Test
    void directDeliveryReturnUsesSharedRewardAndRefund() throws Exception {
        Pending pending = pending(1000, 1, 10000, true);
        var paid = confirmation.confirm(pending.email(), pending.order().id(),
                new TossConfirmationRequest("direct-return", pending.order().tossOrderId(), 9000L));
        Instant after = Instant.now().plusSeconds(61);
        shipping.advance(paid.id(), after);
        shipping.advance(paid.id(), after);
        shipping.advance(paid.id(), after);
        assertThat(members.findByEmail(pending.email()).orElseThrow().getPointBalance()).isEqualTo(2090);
        assertThatThrownBy(() -> cancellation.request(pending.email(), paid.id())).isInstanceOf(IllegalStateException.class);
        returns.request(pending.email(), paid.id(), "불량");
        assertThatThrownBy(() -> returns.approve("other@example.com", null, paid.id())).isInstanceOf(OrderNotFoundException.class);
        returns.approve(operatorEmail(pending.groupBuyId()), null, paid.id());
        assertThat(products.findById(paid.productId()).orElseThrow().getStockQuantity()).isEqualTo(2);
        cancellation.retry(paid.id());
        cancellation.retry(paid.id());
        assertThat(checkout.getMine(pending.email(), paid.id()).returnStatus()).isEqualTo(OrderReturnStatus.REFUNDED);
        assertThat(members.findByEmail(pending.email()).orElseThrow().getPointBalance()).isEqualTo(3000);
        mvc.perform(get("/operator/direct-orders/refund-exclusions").with(user(operatorEmail(pending.groupBuyId())).roles("OPERATOR")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
    }

    private String operatorEmail(Long groupBuyId) {
        return jdbc.queryForObject("SELECT m.email FROM members m "
                + "JOIN products p ON p.owner_id = m.id "
                + "JOIN group_buys g ON g.product_id = p.id WHERE g.id = ?",
                String.class, groupBuyId);
    }

    private Pending pending(long pointAmount) {
        return pending(pointAmount, 1);
    }

    private Pending pending(long pointAmount, int targetQuantity) {
        return pending(pointAmount, targetQuantity, 10000);
    }

    private Pending pending(long pointAmount, int targetQuantity, long unitPrice) {
        return pending(pointAmount, targetQuantity, unitPrice, false);
    }

    private Pending pending(long pointAmount, int targetQuantity, long unitPrice, boolean direct) {
        String email = "toss-" + UUID.randomUUID() + "@example.com";
        Member member = Member.register(email, "test-hash");
        member = members.saveAndFlush(member);
        member.creditSignupPoints(3000);
        members.saveAndFlush(member);
        Member operator = members.saveAndFlush(Member.register(
                "operator-" + UUID.randomUUID() + "@example.com", "test-hash"));
        operator.approveOperator();
        members.saveAndFlush(operator);
        Product product = Product.create(operator, "컵", "설명", "생활", 15000);
        product.configureStock(2);
        product = products.saveAndFlush(product);
        GroupBuy groupBuy = GroupBuy.draft(product, "컵 공동구매", unitPrice, targetQuantity, 2,
                Instant.now().minusSeconds(60), Instant.now().plusSeconds(3600));
        groupBuy.open(Instant.now(), true);
        groupBuy = groupBuys.saveAndFlush(groupBuy);
        MemberAddress address = addresses.saveAndFlush(MemberAddress.create(member, "구매자",
                "01012345678", "12345", "서울시", null, true));
        if (direct) {
            product.configureSale(unitPrice, 2, true, true, Instant.now());
            products.saveAndFlush(product);
        }
        OrderResponse order = direct
                ? checkout.createDirect(email, product.getId(), UUID.randomUUID().toString(), new OrderRequest(1, pointAmount, address.getId()))
                : checkout.create(email, groupBuy.getId(), UUID.randomUUID().toString(), new OrderRequest(1, pointAmount, address.getId()));
        return new Pending(email, groupBuy.getId(), order);
    }

    private record Pending(String email, Long groupBuyId, OrderResponse order) {
    }

    @TestConfiguration
    static class FakeGatewayConfig {
        @Bean
        @Primary
        FakeTossGateway fakeTossGateway() {
            return new FakeTossGateway();
        }
    }

    static class FakeTossGateway implements TossGateway {
        final Map<String, TossPayment> payments = new HashMap<>();
        int confirmCalls;
        boolean rateLimitedBeforeConfirm;
        boolean unavailableOnLookup;
        boolean timeoutAfterConfirm;
        boolean timeoutAfterCancel;
        int cancelCalls;

        @Override
        public TossPayment confirm(String paymentKey, String orderId, long amount, String idempotencyKey) {
            assertThat(idempotencyKey).startsWith("confirm-");
            confirmCalls++;
            if (rateLimitedBeforeConfirm) throw new TossUnavailableException();
            TossPayment payment = new TossPayment(paymentKey, orderId, amount, "DONE");
            payments.put(orderId, payment);
            if (timeoutAfterConfirm) throw new TossUnavailableException();
            return payment;
        }

        @Override
        public Optional<TossPayment> findByOrderId(String orderId) {
            if (unavailableOnLookup) throw new TossUnavailableException();
            return Optional.ofNullable(payments.get(orderId));
        }

        @Override
        public TossPayment cancel(String paymentKey, String reason, String idempotencyKey) {
            assertThat(idempotencyKey).startsWith("cancel-");
            cancelCalls++;
            TossPayment original = payments.values().stream()
                    .filter(payment -> payment.paymentKey().equals(paymentKey)).findFirst().orElseThrow();
            TossPayment cancelled = new TossPayment(paymentKey, original.orderId(),
                    original.totalAmount(), "CANCELED");
            payments.put(original.orderId(), cancelled);
            if (timeoutAfterCancel) throw new TossUnavailableException();
            return cancelled;
        }

        @Override
        public boolean configured() {
            return true;
        }
    }
}
