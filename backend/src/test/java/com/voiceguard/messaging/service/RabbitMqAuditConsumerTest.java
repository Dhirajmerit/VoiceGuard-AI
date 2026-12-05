package com.voiceguard.messaging.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.rabbitmq.client.Channel;
import com.voiceguard.messaging.dto.AuditJobMessage;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import tools.jackson.databind.ObjectMapper;

class RabbitMqAuditConsumerTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void shouldAckWhenAuditCompletes() throws Exception {
        AuditJobProcessor processor = mock(AuditJobProcessor.class);
        AuditJobDispatcher dispatcher = mock(AuditJobDispatcher.class);
        Channel channel = mock(Channel.class);
        RabbitMqAuditConsumer consumer = new RabbitMqAuditConsumer(processor, dispatcher, objectMapper);

        AuditJobMessage payload = new AuditJobMessage(UUID.randomUUID(), UUID.randomUUID(), OffsetDateTime.now(ZoneOffset.UTC));
        Message message = new Message(objectMapper.writeValueAsString(payload).getBytes(StandardCharsets.UTF_8), new MessageProperties());

        when(processor.processAttempt(payload)).thenReturn(AuditJobProcessor.AttemptResult.COMPLETED);

        consumer.handleAuditMessage(message, channel, 11L);

        verify(channel).basicAck(11L, false);
        verify(channel, never()).basicNack(11L, false, false);
        verify(dispatcher, never()).dispatch(any());
    }

    @Test
    void shouldAckAndRedispachWhenRetryScheduled() throws Exception {
        AuditJobProcessor processor = mock(AuditJobProcessor.class);
        AuditJobDispatcher dispatcher = mock(AuditJobDispatcher.class);
        Channel channel = mock(Channel.class);
        RabbitMqAuditConsumer consumer = new RabbitMqAuditConsumer(processor, dispatcher, objectMapper);

        AuditJobMessage payload = new AuditJobMessage(UUID.randomUUID(), UUID.randomUUID(), OffsetDateTime.now(ZoneOffset.UTC));
        Message message = new Message(objectMapper.writeValueAsString(payload).getBytes(StandardCharsets.UTF_8), new MessageProperties());

        when(processor.processAttempt(payload)).thenReturn(AuditJobProcessor.AttemptResult.RETRY_SCHEDULED);

        consumer.handleAuditMessage(message, channel, 22L);

        verify(channel).basicAck(22L, false);
        verify(dispatcher).dispatch(payload);
    }

    @Test
    void shouldNackWithoutRequeueToRouteToDlqWhenDeadLettered() throws Exception {
        AuditJobProcessor processor = mock(AuditJobProcessor.class);
        AuditJobDispatcher dispatcher = mock(AuditJobDispatcher.class);
        Channel channel = mock(Channel.class);
        RabbitMqAuditConsumer consumer = new RabbitMqAuditConsumer(processor, dispatcher, objectMapper);

        AuditJobMessage payload = new AuditJobMessage(UUID.randomUUID(), UUID.randomUUID(), OffsetDateTime.now(ZoneOffset.UTC));
        Message message = new Message(objectMapper.writeValueAsString(payload).getBytes(StandardCharsets.UTF_8), new MessageProperties());

        when(processor.processAttempt(payload)).thenReturn(AuditJobProcessor.AttemptResult.DEAD_LETTERED);

        consumer.handleAuditMessage(message, channel, 33L);

        verify(channel).basicNack(33L, false, false);
        verify(channel, never()).basicAck(33L, false);
    }

    @Test
    void shouldNackMalformedPayloadToDlq() throws Exception {
        AuditJobProcessor processor = mock(AuditJobProcessor.class);
        AuditJobDispatcher dispatcher = mock(AuditJobDispatcher.class);
        Channel channel = mock(Channel.class);
        RabbitMqAuditConsumer consumer = new RabbitMqAuditConsumer(processor, dispatcher, objectMapper);

        Message malformed = new Message("{invalid-json".getBytes(StandardCharsets.UTF_8), new MessageProperties());

        consumer.handleAuditMessage(malformed, channel, 44L);

        verify(channel).basicNack(44L, false, false);
        verify(processor, never()).processAttempt(any());
    }
}
