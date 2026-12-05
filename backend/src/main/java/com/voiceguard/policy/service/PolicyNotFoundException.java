package com.voiceguard.policy.service;

import java.util.UUID;

/**
 * Thrown when a requested policy ID does not exist.
 */
public class PolicyNotFoundException extends RuntimeException {

    public PolicyNotFoundException(UUID policyId) {
        super("Policy not found: " + policyId);
    }
}
