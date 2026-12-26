package com.railsync.payment;

import jakarta.validation.constraints.NotNull;

public record CreatePaymentRequest(@NotNull SimulatedPaymentOutcome outcome) {
}
