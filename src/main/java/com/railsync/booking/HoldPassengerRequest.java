package com.railsync.booking;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record HoldPassengerRequest(
        @NotBlank @Size(max = 160) String fullName,
        @NotNull UUID seatId) {
}
