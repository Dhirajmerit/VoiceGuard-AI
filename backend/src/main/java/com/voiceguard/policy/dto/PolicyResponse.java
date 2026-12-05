package com.voiceguard.policy.dto;

import com.voiceguard.audit.engine.RuleConfig;
import com.voiceguard.policy.model.RuleType;
import com.voiceguard.policy.model.Severity;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Versioned policy configuration response.
 */
public record PolicyResponse(
        UUID id,
        String policyCode,
        int version,
        String name,
        String description,
        Severity severity,
        RuleType ruleType,
        RuleConfig ruleConfig,
        String recommendedAction,
        boolean active,
        OffsetDateTime createdAt
) {
}
