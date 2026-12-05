package com.voiceguard.messaging.service;

import java.util.UUID;

/**
 * Thrown when a requested audit job does not exist.
 */
public class AuditJobNotFoundException extends RuntimeException {

    public AuditJobNotFoundException(UUID id) {
        super("Audit job not found: " + id);
    }

    public AuditJobNotFoundException(String message) {
        super(message);
    }
}
