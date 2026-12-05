package com.voiceguard.messaging.dto;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Queue payload published when a conversation is queued for asynchronous safety evaluation.
 */
public record AuditJobMessage(
        UUID jobId,
        UUID conversationId,
        OffsetDateTime enqueuedAt
) {
}
