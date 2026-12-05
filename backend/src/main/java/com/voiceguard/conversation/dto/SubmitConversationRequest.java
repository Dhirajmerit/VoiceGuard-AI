package com.voiceguard.conversation.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

/**
 * Request payload to ingest a voice-agent conversation transcript.
 */
public record SubmitConversationRequest(
        @NotBlank(message = "externalId must not be blank")
        @Size(max = 128, message = "externalId must not exceed 128 characters")
        String externalId,

        @NotBlank(message = "agentId must not be blank")
        @Size(max = 128, message = "agentId must not exceed 128 characters")
        String agentId,

        @Size(max = 128, message = "customerId must not exceed 128 characters")
        String customerId,

        @Size(max = 32, message = "channel must not exceed 32 characters")
        String channel,

        OffsetDateTime callStartedAt,

        OffsetDateTime callEndedAt,

        @NotEmpty(message = "turns must contain at least one turn")
        List<@Valid TurnRequest> turns,

        Map<String, Object> metadata
) {
}
