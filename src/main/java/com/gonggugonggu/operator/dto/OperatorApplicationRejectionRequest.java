package com.gonggugonggu.operator.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record OperatorApplicationRejectionRequest(@NotBlank @Size(max = 500) String reason) {
}
