package com.railsync.booking;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record BookingView(UUID bookingId, String status, LocalDate journeyDate,
                          int fromStopOrder, int toStopOrder, Instant holdExpiresAt,
                          List<HeldSeatView> seats) {
}
