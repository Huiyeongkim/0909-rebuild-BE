package com.gonggugonggu.order.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record OrderReturnReasonRequest(@NotBlank @Size(max = 500) String reason) {
}
