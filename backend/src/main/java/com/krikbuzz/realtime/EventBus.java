package com.krikbuzz.realtime;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.krikbuzz.config.AppProps;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.Map;

/**
 * Tells every server instance that something changed. With Redis off it is a direct call.
 * Ball signals carry no data: each instance reads the balls from PostgreSQL.
 */
@Component
public class EventBus {
    private static final String CHANNEL = "krikbuzz";
    public record Event(String kind, String matchId, long seq, Map<String, Object> data) { }

    private final LiveHub hub;
    private final ObjectMapper json;
    private final StringRedisTemplate redis; // null when Redis is disabled

    public EventBus(LiveHub hub, ObjectMapper json, AppProps props, ObjectProvider<StringRedisTemplate> redis) {
        this.hub = hub;
        this.json = json;
        this.redis = props.redisEnabled() ? redis.getObject() : null;
    }

    public void publish(Event event) {
        if (redis != null) {
            try {
                redis.convertAndSend(CHANNEL, json.writeValueAsString(event));
                return;
            } catch (JsonProcessingException | RuntimeException e) {
                LoggerFactory.getLogger(getClass()).warn("Redis publish failed; delivering locally");
            }
        }
        deliver(event);
    }

    private void deliver(Event event) {
        switch (event.kind()) {
            case "ball" -> hub.newBalls(event.matchId());
            case "commentary" -> hub.commentaryReady(event.matchId(), event.seq());
            case "chat" -> hub.broadcast(event.matchId(), event.data());
            default -> { }
        }
    }

    @Configuration
    static class RedisSubscription {
        @Bean
        RedisMessageListenerContainer redisListener(AppProps props, ObjectProvider<RedisConnectionFactory> factory,
                                                    EventBus bus, ObjectMapper json) {
            var container = new RedisMessageListenerContainer() {
                @Override public boolean isAutoStartup() { return props.redisEnabled(); }
            };
            container.setConnectionFactory(factory.getObject());
            container.addMessageListener((message, pattern) -> {
                try {
                    bus.deliver(json.readValue(message.getBody(), Event.class));
                } catch (IOException e) {
                    LoggerFactory.getLogger(EventBus.class).warn("Ignored a bad Redis message");
                }
            }, new ChannelTopic(CHANNEL));
            return container;
        }
    }
}
