package com.gonggugonggu.product.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record ProductRequest(@NotBlank @Size(max = 120) String name,
                             @NotBlank @Size(max = 2000) String description,
                             @NotBlank @Size(max = 60) String category,
                             @NotNull @Positive Long regularPrice) {
}
