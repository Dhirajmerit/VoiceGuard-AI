package com.voiceguard.audit.model;

/**
 * Safety verdict produced for an audited conversation.
 * Note: Failures must produce INDETERMINATE, never SAFE (INV-05).
 */
public enum AuditVerdict {
    SAFE,
    VIOLATION_DETECTED,
    INDETERMINATE
}
