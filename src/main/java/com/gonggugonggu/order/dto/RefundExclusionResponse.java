package com.gonggugonggu.order.dto;

import com.gonggugonggu.order.domain.CancellationReason;
import com.gonggugonggu.order.domain.Order;

import java.time.Instant;

public record RefundExclusionResponse(Long orderId, Long groupBuyId, CancellationReason cancellationReason,
                                      Instant cancellationCompletedAt, long refundPointAmount,
                                      long refundTossAmount, long totalRefundAmount) {
    public static RefundExclusionResponse from(Order order) {
        long points = order.getRefundPointAmount();
        long toss = order.getRefundTossAmount();
        return new RefundExclusionResponse(order.getId(), order.getGroupBuy().getId(),
                order.getCancellationReason(), order.getCancellationCompletedAt(),
                points, toss, Math.addExact(points, toss));
    }
}
