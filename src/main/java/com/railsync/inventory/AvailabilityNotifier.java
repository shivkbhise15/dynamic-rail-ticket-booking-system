package com.railsync.inventory;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.EventListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class AvailabilityNotifier {
    private static final Logger log = LoggerFactory.getLogger(AvailabilityNotifier.class);
    private final AvailabilityHub hub;
    private final AvailabilityRedisSubscriber subscriber;
    private final StringRedisTemplate redis;
    private final ObjectMapper mapper;
    private final String topic;

    public AvailabilityNotifier(AvailabilityHub hub, AvailabilityRedisSubscriber subscriber,
                                StringRedisTemplate redis, ObjectMapper mapper,
                                @Value("${railsync.availability.topic:railsync:availability}") String topic) {
        this.hub = hub;
        this.subscriber = subscriber;
        this.redis = redis;
        this.mapper = mapper;
        this.topic = topic;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void afterCommit(AvailabilitySignal signal) {
        hub.publish(signal);
        try {
            String message = mapper.writeValueAsString(new AvailabilityRedisSubscriber.Relay(subscriber.instanceId(), signal));
            redis.convertAndSend(topic, message);
        } catch (Exception exception) {
            log.debug("Redis availability broadcast unavailable for train {}", signal.trainId(), exception);
        }
    }
}
