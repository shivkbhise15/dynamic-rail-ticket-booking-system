package com.railsync.admin;

import java.time.Instant;
import java.util.List;

public record AdminSummary(long registeredUsers, long trains, long seats, long bookings,
                           long heldBookings, long confirmedBookings, long payments,
                           List<RecentBooking> recentBookings) {
    public record RecentBooking(String trainNumber, String journeyDate, String status,
                                String passengerEmail, Instant createdAt) { }
}
