package com.railsync.assistant;

import java.time.LocalDate;
import java.util.List;

public record AssistantReply(String provider, String explanation, ParsedTravelRequest parsedRequest,
                             List<AssistantRecommendation> recommendations) {
    public record ParsedTravelRequest(String originCode, String destinationCode, LocalDate journeyDate,
                                      int passengerCount, String berthPreference, boolean adjacentSeats) { }
}
