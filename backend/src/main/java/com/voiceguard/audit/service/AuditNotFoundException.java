package com.voiceguard.audit.service;

import java.util.UUID;

/**
 * Thrown when a requested audit does not exist.
 */
public class AuditNotFoundException extends RuntimeException {

    public AuditNotFoundException(UUID id) {
        super("Audit not found: " + id);
    }

    public AuditNotFoundException(String message) {
        super(message);
    }
}
