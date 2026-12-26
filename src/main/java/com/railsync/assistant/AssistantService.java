package com.railsync.assistant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class AssistantService {
    private static final Logger log = LoggerFactory.getLogger(AssistantService.class);
    private final MockAssistantProvider mock;
    private final OpenAiAssistantProvider openAi;
    private final AssistantRecommendationService tools;
    private final String provider;
    private final String apiKey;

    public AssistantService(MockAssistantProvider mock, OpenAiAssistantProvider openAi,
                            AssistantRecommendationService tools,
                            @Value("${RAILSYNC_AI_PROVIDER:mock}") String provider,
                            @Value("${OPENAI_API_KEY:}") String apiKey) {
        this.mock = mock;
        this.openAi = openAi;
        this.tools = tools;
        this.provider = provider;
        this.apiKey = apiKey;
    }

    public AssistantReply respond(String message) {
        if (provider.equalsIgnoreCase("openai") && apiKey != null && !apiKey.isBlank()) {
            try { return openAi.respond(message, tools); }
            catch (RuntimeException exception) { log.warn("OpenAI assistant request failed; using the local parser", exception); }
        }
        return mock.respond(message, tools);
    }
}
