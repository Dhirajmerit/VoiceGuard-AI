package com.voiceguard.messaging.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration properties for VoiceGuard asynchronous audit queueing and routing.
 */
@ConfigurationProperties(prefix = "voiceguard.messaging")
public record MessagingProperties(
        String mode,
        String exchange,
        String queue,
        String routingKey,
        String dlx,
        String dlq,
        String dlqRoutingKey
) {
    public boolean isRabbitMqMode() {
        return "rabbitmq".equalsIgnoreCase(mode);
    }
}
