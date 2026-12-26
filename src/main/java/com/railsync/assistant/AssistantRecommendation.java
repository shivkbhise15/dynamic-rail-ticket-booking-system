package com.railsync.assistant;

import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

public record AssistantRecommendation(UUID trainId, String trainNumber, String trainName,
                                      String originCode, String destinationCode,
                                      LocalTime departureTime, LocalTime arrivalTime,
                                      int durationMinutes, String travelClass,
                                      List<SeatSuggestion> seatSuggestions, String reason) {
    public record SeatSuggestion(UUID seatId, String coachCode, String seatNumber,
                                 String berthType, int layoutRow, int layoutColumn) { }
}
