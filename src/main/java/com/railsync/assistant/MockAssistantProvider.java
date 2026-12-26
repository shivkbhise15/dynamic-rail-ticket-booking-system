package com.railsync.assistant;

import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class MockAssistantProvider implements AssistantProvider {
    private static final Map<String, String> STATIONS = Map.of(
            "hyderabad", "HYB", "hyb", "HYB", "chennai", "MAS", "mas", "MAS",
            "guntur", "GNT", "gnt", "GNT", "vijayawada", "BZA", "bza", "BZA",
            "nellore", "NLR", "nlr", "NLR");
    private static final Pattern DATE = Pattern.compile("\\b(20\\d{2}-\\d{2}-\\d{2})\\b");
    private static final Pattern COUNT = Pattern.compile("\\b(\\d+|one|two|three|four|five|six)\\s+(other\\s+)?(passengers?|people|tickets?)\\b", Pattern.CASE_INSENSITIVE);

    @Override
    public AssistantReply respond(String message, ToolExecutor executor) {
        String lower = message.toLowerCase(Locale.ROOT);
        String origin = stationFrom(lower, "from");
        String destination = stationFrom(lower, "to");
        int passengerCount = passengerCount(lower);
        String berth = lower.contains("side lower") ? "SIDE_LOWER" : lower.contains("side upper") ? "SIDE_UPPER"
                : lower.contains("lower") ? "LOWER" : lower.contains("upper") ? "UPPER"
                : lower.contains("middle") ? "MIDDLE" : "ANY";
        LocalDate date = LocalDate.now().plusDays(1);
        Matcher dateMatcher = DATE.matcher(lower);
        if (dateMatcher.find()) date = LocalDate.parse(dateMatcher.group(1));
        boolean adjacent = lower.contains("adjacent") || lower.contains("together") || lower.contains("next to each other");
        AssistantReply.ParsedTravelRequest parsed = new AssistantReply.ParsedTravelRequest(origin, destination,
                date, passengerCount, berth, adjacent);
        if (origin == null || destination == null) {
            return new AssistantReply("mock", "Please include a clear 'from <station> to <station>' route. Supported demo stations include Hyderabad, Chennai, Vijayawada, Guntur, and Nellore.", parsed, List.of());
        }
        List<AssistantRecommendation> recommendations = executor.search(origin, destination, date, passengerCount, berth, adjacent);
        String explanation = recommendations.isEmpty()
                ? "I couldn't find a matching train with enough currently available seats for those preferences. Try another date, class, or berth preference."
                : "I found " + recommendations.size() + " train and class option(s). These seats are suggestions only; the reservation API rechecks inventory when you place a hold.";
        return new AssistantReply("mock", explanation, parsed, recommendations);
    }

    private String stationFrom(String message, String direction) {
        int start = message.indexOf(direction + " ");
        if (start < 0) return null;
        String rest = message.substring(start + direction.length() + 1).trim();
        for (Map.Entry<String, String> entry : STATIONS.entrySet()) {
            if (rest.startsWith(entry.getKey())) return entry.getValue();
        }
        Matcher code = Pattern.compile("^([a-z]{3})\\b").matcher(rest);
        return code.find() ? STATIONS.get(code.group(1)) : null;
    }

    private int passengerCount(String message) {
        Matcher matcher = COUNT.matcher(message);
        if (!matcher.find()) return 1;
        String value = matcher.group(1).toLowerCase(Locale.ROOT);
        int count = switch (value) {
            case "one" -> 1; case "two" -> 2; case "three" -> 3; case "four" -> 4;
            case "five" -> 5; case "six" -> 6; default -> Integer.parseInt(value);
        };
        if (matcher.group(2) != null) count++;
        return Math.min(6, Math.max(1, count));
    }
}
