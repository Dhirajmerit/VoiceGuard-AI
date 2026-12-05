package com.voiceguard.conversation.service;

import java.util.UUID;

/**
 * Thrown when a conversation with the same externalId is submitted more than once (INV-01).
 */
public class DuplicateConversationException extends RuntimeException {

    private final String externalId;
    private final UUID existingConversationId;

    public DuplicateConversationException(String externalId, UUID existingConversationId) {
        super("Conversation with externalId '" + externalId + "' already exists");
        this.externalId = externalId;
        this.existingConversationId = existingConversationId;
    }

    public String getExternalId() {
        return externalId;
    }

    public UUID getExistingConversationId() {
        return existingConversationId;
    }
}
