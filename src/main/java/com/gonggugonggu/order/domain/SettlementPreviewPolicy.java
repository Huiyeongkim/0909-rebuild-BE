package com.gonggugonggu.order.domain;

public final class SettlementPreviewPolicy {
    public static final int PLATFORM_FEE_RATE_PERCENT = 5;

    private SettlementPreviewPolicy() {
    }

    public static long platformFee(long grossOrderAmount) {
        if (grossOrderAmount < 0) {
            throw new IllegalArgumentException("주문 금액이 올바르지 않습니다.");
        }
        return grossOrderAmount / 20;
    }

    public static long estimatedSellerAmount(long grossOrderAmount) {
        return grossOrderAmount - platformFee(grossOrderAmount);
    }
}
