package com.railsync.booking;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record CreateHoldRequest(
        @NotNull UUID trainId,
        @NotNull LocalDate journeyDate,
        int fromStopOrder,
        int toStopOrder,
        @NotNull @Size(min = 1, max = 6) List<@Valid HoldPassengerRequest> passengers) {
}
