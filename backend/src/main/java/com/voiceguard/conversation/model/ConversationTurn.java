package com.voiceguard.conversation.model;

/**
 * Immutable normalized representation of a single turn in a voice transcript.
 */
public record ConversationTurn(
        int turnIndex,
        SpeakerRole speaker,
        String text,
        Long timestampMs
) {
}
