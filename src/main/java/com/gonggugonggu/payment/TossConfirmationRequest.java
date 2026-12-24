package com.gonggugonggu.payment;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record TossConfirmationRequest(@NotBlank String paymentKey, @NotBlank String tossOrderId,
                                      @NotNull Long amount) {
}
