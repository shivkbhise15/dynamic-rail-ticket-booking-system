package com.railsync.timetable;

import java.time.LocalTime;

public record RouteStop(int stopOrder, String stationCode, String stationName,
                        LocalTime arrivalTime, LocalTime departureTime, int dayOffset) {
}
