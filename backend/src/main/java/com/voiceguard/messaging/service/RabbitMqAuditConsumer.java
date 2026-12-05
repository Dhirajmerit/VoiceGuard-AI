package com.voiceguard.messaging.service;

import com.rabbitmq.client.Channel;
import com.voiceguard.messaging.dto.AuditJobMessage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * RabbitMQ consumer that executes audit jobs with manual ACK, bounded retries, and DLQ rejection.
 */
@Component
@ConditionalOnProperty(name = "voiceguard.messaging.mode", havingValue = "rabbitmq")
public class RabbitMqAuditConsumer {

    private static final Logger log = LoggerFactory.getLogger(RabbitMqAuditConsumer.class);

    private final AuditJobProcessor auditJobProcessor;
    private final AuditJobDispatcher dispatcher;
    private final ObjectMapper objectMapper;

    public RabbitMqAuditConsumer(
            AuditJobProcessor auditJobProcessor,
            AuditJobDispatcher dispatcher,
            ObjectMapper objectMapper
    ) {
        this.auditJobProcessor = auditJobProcessor;
        this.dispatcher = dispatcher;
        this.objectMapper = objectMapper;
    }

    @RabbitListener(queues = "${voiceguard.messaging.queue}")
    public void handleAuditMessage(
            Message message,
            Channel channel,
            @Header(AmqpHeaders.DELIVERY_TAG) long deliveryTag
    ) throws IOException {
        AuditJobMessage jobMessage;
        try {
            String json = new String(message.getBody(), StandardCharsets.UTF_8);
            jobMessage = objectMapper.readValue(json, AuditJobMessage.class);
        } catch (Exception ex) {
            log.error("Malformed audit job payload; rejecting to DLQ", ex);
            channel.basicNack(deliveryTag, false, false);
            return;
        }

        AuditJobProcessor.AttemptResult result = auditJobProcessor.processAttempt(jobMessage);
        switch (result) {
            case COMPLETED -> channel.basicAck(deliveryTag, false);
            case RETRY_SCHEDULED -> {
                channel.basicAck(deliveryTag, false);
                dispatcher.dispatch(jobMessage);
            }
            case DEAD_LETTERED -> {
                log.warn("Audit job {} exhausted retries; dead-lettering via basicNack(requeue=false)", jobMessage.jobId());
                channel.basicNack(deliveryTag, false, false);
            }
        }
    }

    @RabbitListener(queues = "${voiceguard.messaging.dlq}")
    public void observeDeadLetter(Message message) {
        String payload = new String(message.getBody(), StandardCharsets.UTF_8);
        log.error("Observed dead-lettered audit message on DLQ: {}", payload);
    }
}
