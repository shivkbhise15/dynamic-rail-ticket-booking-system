package com.railsync.assistant;

import com.railsync.api.ApiException;
import com.railsync.inventory.CoachLayout;
import com.railsync.inventory.SeatAvailability;
import com.railsync.inventory.SeatAvailabilityService;
import com.railsync.inventory.SeatStatus;
import com.railsync.timetable.TrainSearchResult;
import com.railsync.timetable.TrainSearchService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

@Service
public class AssistantRecommendationService implements AssistantProvider.ToolExecutor {
    private final TrainSearchService trains;
    private final SeatAvailabilityService seats;

    public AssistantRecommendationService(TrainSearchService trains, SeatAvailabilityService seats) {
        this.trains = trains;
        this.seats = seats;
    }

    @Override
    public List<AssistantRecommendation> search(String originCode, String destinationCode, LocalDate date,
                                                int passengerCount, String berthPreference, boolean adjacentSeats) {
        if (passengerCount < 1 || passengerCount > 6) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PASSENGER_COUNT", "Passenger count must be between 1 and 6.");
        }
        String preferred = berthPreference == null ? "ANY" : berthPreference.trim().toUpperCase(Locale.ROOT);
        if (!List.of("ANY", "LOWER", "MIDDLE", "UPPER", "SIDE_LOWER", "SIDE_UPPER", "SEAT").contains(preferred)) {
            preferred = "ANY";
        }
        final String requestedBerth = preferred;
        List<TrainSearchResult> results = trains.search(originCode, destinationCode, date);
        List<AssistantRecommendation> recommendations = new ArrayList<>();
        for (TrainSearchResult train : results) {
            for (String travelClass : train.travelClasses()) {
                List<CoachLayout> layouts = seats.layouts(train.trainId(), date, train.originStopOrder(),
                        train.destinationStopOrder(), travelClass);
                List<AvailableSeat> available = layouts.stream().flatMap(coach -> coach.seats().stream()
                                .filter(seat -> seat.status() == SeatStatus.AVAILABLE)
                                .filter(seat -> requestedBerth.equals("ANY") || seat.berthType().equals(requestedBerth))
                                .map(seat -> new AvailableSeat(coach.coachCode(), seat)))
                        .sorted(Comparator.comparing((AvailableSeat item) -> item.seat().layoutRow())
                                .thenComparing(item -> item.seat().layoutColumn()))
                        .toList();
                if (available.size() < passengerCount) continue;
                List<AvailableSeat> chosen = adjacentSeats ? adjacent(available, passengerCount) : available.subList(0, passengerCount);
                if (chosen.size() < passengerCount) continue;
                List<AssistantRecommendation.SeatSuggestion> suggestions = chosen.stream().map(item ->
                        new AssistantRecommendation.SeatSuggestion(item.seat().seatId(), item.coachCode(),
                                item.seat().seatNumber(), item.seat().berthType(), item.seat().layoutRow(),
                                item.seat().layoutColumn())).toList();
                String reason = requestedBerth.equals("ANY") ? "Available seats on this route and class."
                        : "Matches the requested " + requestedBerth.toLowerCase(Locale.ROOT).replace('_', ' ') + " berth preference.";
                recommendations.add(new AssistantRecommendation(train.trainId(), train.trainNumber(), train.trainName(),
                        train.originCode(), train.destinationCode(), train.departureTime(), train.arrivalTime(),
                        train.journeyDurationMinutes(), travelClass, suggestions, reason));
            }
        }
        return recommendations.stream().limit(8).toList();
    }

    private List<AvailableSeat> adjacent(List<AvailableSeat> seats, int count) {
        for (AvailableSeat first : seats) {
            List<AvailableSeat> group = seats.stream().filter(item -> item.coachCode().equals(first.coachCode()))
                    .filter(item -> Math.abs(item.seat().layoutRow() - first.seat().layoutRow())
                            + Math.abs(item.seat().layoutColumn() - first.seat().layoutColumn()) <= count - 1)
                    .sorted(Comparator.comparingInt(item -> Math.abs(item.seat().layoutRow() - first.seat().layoutRow())
                            + Math.abs(item.seat().layoutColumn() - first.seat().layoutColumn())))
                    .limit(count).toList();
            if (group.size() == count) return group;
        }
        return List.of();
    }

    private record AvailableSeat(String coachCode, SeatAvailability seat) { }
}
