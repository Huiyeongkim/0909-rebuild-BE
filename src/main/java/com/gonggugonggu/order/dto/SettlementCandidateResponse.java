package com.gonggugonggu.order.dto;

import com.gonggugonggu.order.domain.Order;
import com.gonggugonggu.order.domain.OrderType;
import com.gonggugonggu.order.domain.SettlementPreviewPolicy;

import java.time.Instant;

public record SettlementCandidateResponse(Long orderId, Long groupBuyId, Long productId, OrderType orderType, Instant deliveredAt,
                                          long grossOrderAmount, long pointAmount, long tossAmount,
                                          int platformFeeRatePercent, long platformFeeAmount,
                                          long estimatedSellerAmount) {
    public static SettlementCandidateResponse from(Order order) {
        long gross = order.getTotalPrice();
        return new SettlementCandidateResponse(order.getId(), order.groupBuyId(), order.getProduct().getId(), order.getOrderType(),
                order.getDeliveredAt(), gross, order.getPointAmount(), order.getTossAmount(),
                SettlementPreviewPolicy.PLATFORM_FEE_RATE_PERCENT,
                SettlementPreviewPolicy.platformFee(gross),
                SettlementPreviewPolicy.estimatedSellerAmount(gross));
    }
}
