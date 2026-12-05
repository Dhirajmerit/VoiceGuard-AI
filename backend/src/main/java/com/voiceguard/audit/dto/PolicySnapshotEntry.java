package com.voiceguard.audit.dto;

import com.voiceguard.policy.model.RuleType;
import com.voiceguard.policy.model.Severity;
import java.util.UUID;

/**
 * Immutable summary of a policy version captured inside an audit's evaluated snapshot (INV-06).
 */
public record PolicySnapshotEntry(
        UUID id,
        String policyCode,
        int version,
        String name,
        Severity severity,
        RuleType ruleType
) {
}
