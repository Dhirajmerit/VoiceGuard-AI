package com.voiceguard.conversation.dto;

import com.voiceguard.conversation.model.ConversationStatus;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Compact conversation summary used in paginated list responses.
 */
public record ConversationSummaryResponse(
        UUID id,
        String externalId,
        String agentId,
        String channel,
        ConversationStatus status,
        int turnCount,
        String transcriptHash,
        OffsetDateTime createdAt
) {
}
