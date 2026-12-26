package com.railsync.events;

import com.fasterxml.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.UUID;

public record DomainEvent(UUID id, String aggregateType, UUID aggregateId,
                          String eventType, JsonNode payload, Instant occurredAt) {
}
