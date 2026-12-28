package com.gonggugonggu.notification.dto;

import com.gonggugonggu.notification.domain.NotificationType;
import com.gonggugonggu.notification.domain.OperatorNotification;

import java.time.Instant;

public record NotificationResponse(Long id, NotificationType type, Long groupBuyId, Long productId, Long orderId,
                                   Integer quantity, Integer paidQuantity, Integer targetQuantity,
                                   Instant createdAt, Instant readAt) {
    public static NotificationResponse from(OperatorNotification notification) {
        return new NotificationResponse(notification.getId(), notification.getType(),
                notification.getGroupBuy() == null ? null : notification.getGroupBuy().getId(), notification.getProduct().getId(), notification.getOrderId(), notification.getQuantity(),
                notification.getPaidQuantity(), notification.getTargetQuantity(),
                notification.getCreatedAt(), notification.getReadAt());
    }
}
