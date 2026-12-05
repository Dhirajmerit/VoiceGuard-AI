package com.voiceguard.conversation.model;

/**
 * Lifecycle state of an ingested voice-agent conversation.
 */
public enum ConversationStatus {
    RECEIVED,
    QUEUED,
    PROCESSING,
    COMPLETED,
    FAILED
}
