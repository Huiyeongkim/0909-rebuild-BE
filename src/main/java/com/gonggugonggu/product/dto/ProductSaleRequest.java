package com.gonggugonggu.product.dto;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
public record ProductSaleRequest(@NotNull @Min(1) Long salePrice,
                                 @NotNull @Min(0) Integer stockQuantity,
                                 @NotNull Boolean saleEnabled) {}
