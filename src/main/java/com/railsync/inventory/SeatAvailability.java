package com.railsync.inventory;

import java.util.UUID;

public record SeatAvailability(UUID seatId, String seatNumber, String berthType,
                               int layoutRow, int layoutColumn, SeatStatus status) {
}
