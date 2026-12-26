package com.railsync.events;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Component
@ConditionalOnProperty(prefix = "railsync.events", name = "enabled", havingValue = "true", matchIfMissing = true)
public class OutboxPublisher {
    private static final Logger log = LoggerFactory.getLogger(OutboxPublisher.class);
    private final JdbcTemplate jdbc;
    private final KafkaTemplate<String, String> kafka;
    private final ObjectMapper mapper;
    private final String topic;

    public OutboxPublisher(JdbcTemplate jdbc, KafkaTemplate<String, String> kafka, ObjectMapper mapper,
                           @Value("${railsync.events.topic}") String topic) {
        this.jdbc = jdbc;
        this.kafka = kafka;
        this.mapper = mapper;
        this.topic = topic;
    }

    @Scheduled(fixedDelayString = "${railsync.events.outbox-interval}")
    @Transactional
    public void publishBatch() {
        List<OutboxRow> rows = jdbc.query("""
                SELECT id, aggregate_type, aggregate_id, event_type, payload::text, occurred_at
                FROM outbox_event WHERE published_at IS NULL
                ORDER BY occurred_at FOR UPDATE SKIP LOCKED LIMIT 50
                """, (rs, rowNum) -> new OutboxRow(rs.getObject("id", UUID.class), rs.getString("aggregate_type"),
                rs.getObject("aggregate_id", UUID.class), rs.getString("event_type"), rs.getString("payload"),
                rs.getTimestamp("occurred_at").toInstant()));
        for (OutboxRow row : rows) {
            try {
                JsonNode payload = mapper.readTree(row.payload());
                DomainEvent event = new DomainEvent(row.id(), row.aggregateType(), row.aggregateId(),
                        row.eventType(), payload, row.occurredAt());
                String body = mapper.writeValueAsString(event);
                kafka.send(topic, row.aggregateId().toString(), body).get(10, TimeUnit.SECONDS);
                jdbc.update("UPDATE outbox_event SET published_at = ?, attempts = attempts + 1 WHERE id = ?",
                        Timestamp.from(Instant.now()), row.id());
            } catch (Exception exception) {
                jdbc.update("UPDATE outbox_event SET attempts = attempts + 1 WHERE id = ?", row.id());
                log.warn("Outbox publish failed for event {} (attempt {})", row.id(), exception);
            }
        }
    }

    private record OutboxRow(UUID id, String aggregateType, UUID aggregateId, String eventType,
                             String payload, Instant occurredAt) { }
}
