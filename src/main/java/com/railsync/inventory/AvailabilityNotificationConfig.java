package com.railsync.inventory;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;

@Configuration
@ConditionalOnProperty(prefix = "railsync.availability", name = "redis-listener", havingValue = "true", matchIfMissing = true)
public class AvailabilityNotificationConfig {
    @Bean
    RedisMessageListenerContainer availabilityRedisListener(RedisConnectionFactory connectionFactory,
                                                             AvailabilityRedisSubscriber subscriber,
                                                             @Value("${railsync.availability.topic:railsync:availability}") String topic) {
        RedisMessageListenerContainer container = new RedisMessageListenerContainer();
        container.setConnectionFactory(connectionFactory);
        container.addMessageListener(subscriber::onMessage, new ChannelTopic(topic));
        return container;
    }
}
