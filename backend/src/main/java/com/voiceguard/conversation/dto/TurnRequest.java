package com.voiceguard.conversation.dto;

import com.voiceguard.conversation.model.SpeakerRole;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * Request payload for a single transcript turn.
 */
public record TurnRequest(
        @Min(value = 0, message = "turnIndex must be >= 0")
        Integer turnIndex,

        @NotNull(message = "speaker is required")
        SpeakerRole speaker,

        @NotBlank(message = "text must not be blank")
        String text,

        @Min(value = 0, message = "timestampMs must be >= 0")
        Long timestampMs
) {
}
