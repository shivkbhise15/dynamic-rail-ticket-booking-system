package com.railsync.assistant;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@Component
public class OpenAiAssistantProvider implements AssistantProvider {
    private static final String TOOL_NAME = "search_trains_and_seats";
    private final String apiKey;
    private final String model;
    private final RestClient client;
    private final ObjectMapper mapper;
    private final Object tool;

    public OpenAiAssistantProvider(@Value("${OPENAI_API_KEY:}") String apiKey,
                                   @Value("${OPENAI_MODEL:gpt-6.3-astra}") String model,
                                   ObjectMapper mapper) {
        this.apiKey = apiKey;
        this.model = model;
        this.mapper = mapper;
        this.client = RestClient.builder().baseUrl("https://api.openai.com/v1").build();
        this.tool = Map.of("type", "function", "name", TOOL_NAME,
                "description", "Search simulated RailSync trains and current available seat suggestions for a route.",
                "strict", true,
                "parameters", Map.of("type", "object", "properties", Map.of(
                        "originCode", Map.of("type", "string", "description", "Three-letter station code"),
                        "destinationCode", Map.of("type", "string", "description", "Three-letter station code"),
                        "journeyDate", Map.of("type", "string", "format", "date"),
                        "passengerCount", Map.of("type", "integer", "minimum", 1, "maximum", 6),
                        "berthPreference", Map.of("type", "string", "enum", List.of("ANY", "LOWER", "MIDDLE", "UPPER", "SIDE_LOWER", "SIDE_UPPER", "SEAT")),
                        "adjacentSeats", Map.of("type", "boolean")),
                        "required", List.of("originCode", "destinationCode", "journeyDate", "passengerCount", "berthPreference", "adjacentSeats"),
                        "additionalProperties", false));
    }

    @Override
    public AssistantReply respond(String message, ToolExecutor executor) {
        if (apiKey == null || apiKey.isBlank()) throw new IllegalStateException("OpenAI API key is not configured");
        JsonNode first = request(Map.of("model", model,
                "instructions", "You are RailSync's travel assistant. Use the search_trains_and_seats function before making any recommendation. Only report results returned by the tool. You may never place holds, take payments, or confirm bookings. Explain that suggestions are not reservations.",
                "tools", List.of(tool), "input", message));
        JsonNode call = null;
        for (JsonNode item : first.path("output")) {
            if (item.path("type").asText().equals("function_call") && item.path("name").asText().equals(TOOL_NAME)) {
                call = item;
                break;
            }
        }
        if (call == null) return new AssistantReply("openai", outputText(first), null, List.of());
        JsonNode args = parse(call.path("arguments").asText());
        String origin = args.path("originCode").asText();
        String destination = args.path("destinationCode").asText();
        LocalDate date = LocalDate.parse(args.path("journeyDate").asText());
        int passengers = args.path("passengerCount").asInt(1);
        String berth = args.path("berthPreference").asText("ANY");
        boolean adjacent = args.path("adjacentSeats").asBoolean(false);
        List<AssistantRecommendation> recommendations = executor.search(origin, destination, date, passengers, berth, adjacent);
        AssistantReply.ParsedTravelRequest parsed = new AssistantReply.ParsedTravelRequest(origin, destination,
                date, passengers, berth, adjacent);
        try {
            String toolOutput = mapper.writeValueAsString(recommendations);
            JsonNode finalResponse = request(Map.of("model", model,
                    "instructions", "Summarize only the returned RailSync search results. Clearly state that the seat suggestions are not reservations and the backend revalidates them when held. Never claim a booking is confirmed.",
                    "previous_response_id", first.path("id").asText(), "tools", List.of(tool),
                    "input", List.of(Map.of("type", "function_call_output", "call_id", call.path("call_id").asText(), "output", toolOutput))));
            return new AssistantReply("openai", outputText(finalResponse), parsed, recommendations);
        } catch (Exception exception) {
            return new AssistantReply("openai", "I found options, but could not generate an explanation. The recommendations below come directly from current backend inventory.", parsed, recommendations);
        }
    }

    private JsonNode request(Object body) {
        return client.post().uri("/responses").contentType(MediaType.APPLICATION_JSON)
                .header("Authorization", "Bearer " + apiKey).body(body).retrieve().body(JsonNode.class);
    }

    private JsonNode parse(String json) {
        try { return mapper.readTree(json); } catch (Exception exception) { throw new IllegalArgumentException("Model tool arguments were invalid", exception); }
    }

    private String outputText(JsonNode response) {
        String direct = response.path("output_text").asText("");
        if (!direct.isBlank()) return direct;
        StringBuilder result = new StringBuilder();
        for (JsonNode item : response.path("output")) {
            if (!item.path("type").asText().equals("message")) continue;
            for (JsonNode content : item.path("content")) {
                if (content.path("type").asText().equals("output_text")) result.append(content.path("text").asText());
            }
        }
        return result.toString();
    }
}
