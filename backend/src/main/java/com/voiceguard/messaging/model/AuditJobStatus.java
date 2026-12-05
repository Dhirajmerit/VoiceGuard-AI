package com.voiceguard.messaging.model;

/**
 * Execution lifecycle of an asynchronous conversation audit job.
 */
public enum AuditJobStatus {
    QUEUED,
    PROCESSING,
    RETRY_SCHEDULED,
    COMPLETED,
    DEAD_LETTERED
}
