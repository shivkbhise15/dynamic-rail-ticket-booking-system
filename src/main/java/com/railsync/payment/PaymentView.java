package com.railsync.payment;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PaymentView(UUID paymentId, UUID bookingId, String providerReference,
                          BigDecimal amount, String currency, String status,
                          Instant createdAt, Instant updatedAt) {
}
