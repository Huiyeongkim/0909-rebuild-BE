package com.gonggugonggu.order.dto;

import com.gonggugonggu.order.domain.Order;

import java.time.Instant;

public record SettlementCandidateResponse(Long orderId, Long groupBuyId, Instant deliveredAt,
                                          long grossOrderAmount, long pointAmount, long tossAmount) {
    public static SettlementCandidateResponse from(Order order) {
        return new SettlementCandidateResponse(order.getId(), order.getGroupBuy().getId(),
                order.getDeliveredAt(), order.getTotalPrice(), order.getPointAmount(),
                order.getTossAmount());
    }
}
