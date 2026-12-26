package com.railsync.inventory;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.connection.Message;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class AvailabilityRedisSubscriber {
    private final ObjectMapper mapper;
    private final AvailabilityHub hub;
    private final String instanceId = UUID.randomUUID().toString();

    public AvailabilityRedisSubscriber(ObjectMapper mapper, AvailabilityHub hub) {
        this.mapper = mapper;
        this.hub = hub;
    }

    public String instanceId() { return instanceId; }

    public void onMessage(Message message, byte[] pattern) {
        try {
            Relay relay = mapper.readValue(message.getBody(), Relay.class);
            if (!instanceId.equals(relay.origin())) hub.publish(relay.signal());
        } catch (Exception ignored) {
            // Invalid or stale pub/sub messages are discarded; PostgreSQL remains authoritative.
        }
    }

    public record Relay(String origin, AvailabilitySignal signal) { }
}
