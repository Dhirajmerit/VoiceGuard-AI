package com.voiceguard.messaging.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.voiceguard.messaging.model.AuditJobStatus;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Observable job status response for monitoring queues, queue delay, and dead-lettered jobs (INV-07).
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record AuditJobResponse(
        UUID id,
        UUID conversationId,
        String externalId,
        AuditJobStatus status,
        int attemptCount,
        int maxAttempts,
        String queueName,
        String routingKey,
        String lastError,
        OffsetDateTime queuedAt,
        OffsetDateTime startedAt,
        OffsetDateTime completedAt,
        Long queueDelayMs,
        OffsetDateTime updatedAt
) {
}
