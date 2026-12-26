package com.railsync.booking;

import java.util.UUID;

public record HeldSeatView(UUID seatId, String seatNumber, String passengerName, String state) {
}
