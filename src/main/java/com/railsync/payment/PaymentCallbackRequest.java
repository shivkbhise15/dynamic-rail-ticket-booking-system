package com.railsync.payment;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record PaymentCallbackRequest(@NotBlank @Size(max = 128) String callbackKey,
                                     @NotNull PaymentCallbackStatus status) {
}
