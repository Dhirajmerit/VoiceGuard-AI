package com.voiceguard.messaging.service;

import com.voiceguard.messaging.config.MessagingProperties;
import com.voiceguard.messaging.dto.AuditJobMessage;
import java.nio.charset.StandardCharsets;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * Publishes persistent JSON audit job messages to RabbitMQ.
 */
@Component
@ConditionalOnProperty(name = "voiceguard.messaging.mode", havingValue = "rabbitmq")
public class RabbitMqAuditJobDispatcher implements AuditJobDispatcher {

    private final RabbitTemplate rabbitTemplate;
    private final MessagingProperties properties;
    private final ObjectMapper objectMapper;

    public RabbitMqAuditJobDispatcher(
            RabbitTemplate rabbitTemplate,
            MessagingProperties properties,
            ObjectMapper objectMapper
    ) {
        this.rabbitTemplate = rabbitTemplate;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    @Override
    public void dispatch(AuditJobMessage payload) {
        String json = objectMapper.writeValueAsString(payload);
        MessageProperties msgProps = new MessageProperties();
        msgProps.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        msgProps.setContentEncoding(StandardCharsets.UTF_8.name());
        msgProps.setDeliveryMode(MessageDeliveryMode.PERSISTENT);
        msgProps.setMessageId(payload.jobId().toString());
        Message message = new Message(json.getBytes(StandardCharsets.UTF_8), msgProps);
        rabbitTemplate.send(properties.exchange(), properties.routingKey(), message);
    }
}
