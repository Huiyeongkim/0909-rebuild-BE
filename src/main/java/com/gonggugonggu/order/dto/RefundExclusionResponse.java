package com.gonggugonggu.order.dto;

import com.gonggugonggu.order.domain.CancellationReason;
import com.gonggugonggu.order.domain.Order;
import com.gonggugonggu.order.domain.OrderType;

import java.time.Instant;

public record RefundExclusionResponse(Long orderId, Long groupBuyId, Long productId, OrderType orderType, CancellationReason cancellationReason,
                                      Instant cancellationCompletedAt, long refundPointAmount,
                                      long refundTossAmount, long totalRefundAmount) {
    public static RefundExclusionResponse from(Order order) {
        long points = order.getRefundPointAmount();
        long toss = order.getRefundTossAmount();
        return new RefundExclusionResponse(order.getId(), order.groupBuyId(), order.getProduct().getId(), order.getOrderType(),
                order.getCancellationReason(), order.getCancellationCompletedAt(),
                points, toss, Math.addExact(points, toss));
    }
}
