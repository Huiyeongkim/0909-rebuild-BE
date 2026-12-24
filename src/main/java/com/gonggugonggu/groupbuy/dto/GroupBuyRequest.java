package com.gonggugonggu.groupbuy.dto;

import jakarta.validation.constraints.NotNull;

import java.time.Instant;

public record GroupBuyRequest(@NotNull Long productId, @NotNull String title,
                              @NotNull Long unitPrice, @NotNull Integer targetQuantity,
                              @NotNull Integer maxQuantity, @NotNull Instant startsAt,
                              @NotNull Instant endsAt) {
}
