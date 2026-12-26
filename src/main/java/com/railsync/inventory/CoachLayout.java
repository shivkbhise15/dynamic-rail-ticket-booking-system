package com.railsync.inventory;

import java.util.List;
import java.util.UUID;

public record CoachLayout(UUID coachId, String coachCode, String travelClass, int coachOrder,
                          List<SeatAvailability> seats) {
}
