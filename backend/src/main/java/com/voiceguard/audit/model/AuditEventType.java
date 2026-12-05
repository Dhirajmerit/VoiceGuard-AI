package com.voiceguard.audit.model;

/**
 * Lifecycle and human-review events recorded for an audit (INV-07 observability).
 */
public enum AuditEventType {
    AUDIT_STARTED,
    DETERMINISTIC_EVAL_COMPLETED,
    AI_EVAL_COMPLETED,
    AI_EVAL_FAILED,
    INVARIANT_CHECK_PASSED,
    AUDIT_COMPLETED,
    AUDIT_FAILED,
    AUDIT_RETRIED,
    HUMAN_REVIEW_SUBMITTED
}
