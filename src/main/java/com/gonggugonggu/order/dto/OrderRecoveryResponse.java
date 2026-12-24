package com.gonggugonggu.order.dto;

import com.gonggugonggu.order.domain.Order;
import com.gonggugonggu.order.domain.OrderStatus;
import com.gonggugonggu.order.domain.OrderReturnStatus;

import java.time.Instant;

public record OrderRecoveryResponse(Long orderId, Long groupBuyId, OrderStatus status,
                                    OrderReturnStatus returnStatus, Instant paymentExpiresAt,
                                    Instant recoveryStartedAt, int recoveryAttempts,
                                    Instant nextRecoveryAttemptAt, String recoveryErrorCode,
                                    boolean reviewRequired) {
    public static OrderRecoveryResponse from(Order order, Instant now) {
        boolean reviewRequired = order.getRecoveryAttempts() >= 10
                || order.getRecoveryStartedAt() != null
                && !order.getRecoveryStartedAt().isAfter(now.minusSeconds(3600));
        return new OrderRecoveryResponse(order.getId(), order.getGroupBuy().getId(), order.getStatus(),
                order.getReturnStatus(), order.getPaymentExpiresAt(), order.getRecoveryStartedAt(),
                order.getRecoveryAttempts(), order.getNextRecoveryAttemptAt(),
                order.getRecoveryErrorCode(), reviewRequired);
    }
}
