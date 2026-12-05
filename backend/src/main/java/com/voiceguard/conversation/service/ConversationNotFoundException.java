package com.voiceguard.conversation.service;

import java.util.UUID;

/**
 * Thrown when a requested conversation does not exist.
 */
public class ConversationNotFoundException extends RuntimeException {

    private final UUID conversationId;

    public ConversationNotFoundException(UUID conversationId) {
        super("Conversation not found: " + conversationId);
        this.conversationId = conversationId;
    }

    public UUID getConversationId() {
        return conversationId;
    }
}
