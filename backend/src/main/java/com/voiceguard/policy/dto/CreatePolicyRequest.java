package com.voiceguard.policy.dto;

import com.voiceguard.audit.engine.RuleConfig;
import com.voiceguard.policy.model.RuleType;
import com.voiceguard.policy.model.Severity;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Request payload to create a new policy or publish a new immutable version of an existing policyCode.
 */
public record CreatePolicyRequest(
        @NotBlank(message = "policyCode must not be blank")
        @Size(max = 64, message = "policyCode must not exceed 64 characters")
        String policyCode,

        @NotBlank(message = "name must not be blank")
        @Size(max = 160, message = "name must not exceed 160 characters")
        String name,

        @NotBlank(message = "description must not be blank")
        String description,

        @NotNull(message = "severity is required")
        Severity severity,

        @NotNull(message = "ruleType is required")
        RuleType ruleType,

        @NotNull(message = "ruleConfig is required")
        RuleConfig ruleConfig,

        @NotBlank(message = "recommendedAction must not be blank")
        @Size(max = 255, message = "recommendedAction must not exceed 255 characters")
        String recommendedAction,

        Boolean active
) {
}
