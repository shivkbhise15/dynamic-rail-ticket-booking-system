package com.railsync.assistant;

import java.time.LocalDate;
import java.util.List;

public interface AssistantProvider {
    AssistantReply respond(String message, ToolExecutor executor);

    interface ToolExecutor {
        List<AssistantRecommendation> search(String originCode, String destinationCode, LocalDate date,
                                             int passengerCount, String berthPreference, boolean adjacentSeats);
    }
}
