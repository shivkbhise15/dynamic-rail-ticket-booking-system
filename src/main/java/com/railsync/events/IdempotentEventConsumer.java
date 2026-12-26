package com.railsync.events;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Component
@ConditionalOnProperty(prefix = "railsync.events", name = "enabled", havingValue = "true", matchIfMissing = true)
public class IdempotentEventConsumer {
    private static final Logger log = LoggerFactory.getLogger(IdempotentEventConsumer.class);
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;

    public IdempotentEventConsumer(JdbcTemplate jdbc, ObjectMapper mapper) {
        this.jdbc = jdbc;
        this.mapper = mapper;
    }

    @KafkaListener(topics = "${railsync.events.topic}")
    @Transactional
    public void consume(String body) throws Exception {
        DomainEvent event = mapper.readValue(body, DomainEvent.class);
        int inserted = jdbc.update("""
                INSERT INTO processed_event (consumer_name, event_id) VALUES ('railsync-audit', ?)
                ON CONFLICT DO NOTHING
                """, event.id());
        if (inserted == 1) log.info("Consumed RailSync event {} ({})", event.id(), event.eventType());
    }
}
