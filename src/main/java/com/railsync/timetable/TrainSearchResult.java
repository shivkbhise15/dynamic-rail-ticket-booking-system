package com.railsync.timetable;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

public record TrainSearchResult(
        UUID trainId,
        String trainNumber,
        String trainName,
        LocalDate journeyDate,
        String originCode,
        String originName,
        String destinationCode,
        String destinationName,
        int originStopOrder,
        int destinationStopOrder,
        LocalTime departureTime,
        LocalTime arrivalTime,
        int journeyDurationMinutes,
        List<String> travelClasses) {
}
