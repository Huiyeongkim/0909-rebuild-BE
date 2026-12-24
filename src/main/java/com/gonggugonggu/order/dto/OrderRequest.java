package com.gonggugonggu.order.dto;

import jakarta.validation.constraints.NotNull;

public record OrderRequest(@NotNull Integer quantity, @NotNull Long pointAmount,
                           @NotNull Long addressId) {
}
