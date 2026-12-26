package com.railsync.inventory;

import java.time.LocalDate;
import java.util.UUID;

public record AvailabilitySignal(UUID trainId, LocalDate journeyDate, int fromStopOrder, int toStopOrder) {
}
