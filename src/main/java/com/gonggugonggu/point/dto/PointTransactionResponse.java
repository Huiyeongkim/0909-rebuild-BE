package com.gonggugonggu.point.dto;

import com.gonggugonggu.point.domain.PointTransaction;

import java.time.Instant;

public record PointTransactionResponse(Long id, String type, long amount, Instant createdAt) {
    public static PointTransactionResponse from(PointTransaction transaction) {
        return new PointTransactionResponse(transaction.getId(), transaction.getType(),
                transaction.getAmount(), transaction.getCreatedAt());
    }
}
