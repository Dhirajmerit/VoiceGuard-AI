package com.voiceguard.messaging.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Declares RabbitMQ exchanges, primary audit queue, and dead-letter queue topology.
 */
@Configuration
@ConditionalOnProperty(name = "voiceguard.messaging.mode", havingValue = "rabbitmq")
public class RabbitMqTopologyConfig {

    @Bean
    DirectExchange auditExchange(MessagingProperties properties) {
        return new DirectExchange(properties.exchange(), true, false);
    }

    @Bean
    DirectExchange auditDeadLetterExchange(MessagingProperties properties) {
        return new DirectExchange(properties.dlx(), true, false);
    }

    @Bean
    Queue auditQueue(MessagingProperties properties) {
        return QueueBuilder.durable(properties.queue())
                .withArgument("x-dead-letter-exchange", properties.dlx())
                .withArgument("x-dead-letter-routing-key", properties.dlqRoutingKey())
                .build();
    }

    @Bean
    Queue auditDeadLetterQueue(MessagingProperties properties) {
        return QueueBuilder.durable(properties.dlq()).build();
    }

    @Bean
    Binding auditQueueBinding(Queue auditQueue, DirectExchange auditExchange, MessagingProperties properties) {
        return BindingBuilder.bind(auditQueue).to(auditExchange).with(properties.routingKey());
    }

    @Bean
    Binding auditDlqBinding(
            Queue auditDeadLetterQueue,
            DirectExchange auditDeadLetterExchange,
            MessagingProperties properties
    ) {
        return BindingBuilder.bind(auditDeadLetterQueue).to(auditDeadLetterExchange).with(properties.dlqRoutingKey());
    }
}
