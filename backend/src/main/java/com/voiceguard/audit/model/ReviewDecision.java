package com.voiceguard.audit.model;

/**
 * Decision recorded by a human reviewer on an audit report.
 */
public enum ReviewDecision {
    CONFIRMED_VIOLATION,
    FALSE_POSITIVE,
    ESCALATED,
    ACKNOWLEDGED
}
