package com.voiceguard.conversation.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.voiceguard.conversation.model.ConversationStatus;
import com.voiceguard.conversation.model.ConversationTurn;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Full conversation resource returned by ingestion and detail lookup APIs.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ConversationResponse(
        UUID id,
        String externalId,
        String agentId,
        String customerId,
        String channel,
        ConversationStatus status,
        int turnCount,
        List<ConversationTurn> turns,
        String transcriptHash,
        Map<String, Object> metadata,
        OffsetDateTime callStartedAt,
        OffsetDateTime callEndedAt,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {
}
