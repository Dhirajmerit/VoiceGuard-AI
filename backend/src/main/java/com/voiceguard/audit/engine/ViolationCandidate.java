package com.voiceguard.audit.engine;

import com.voiceguard.audit.model.DetectorSource;
import com.voiceguard.conversation.model.SpeakerRole;
import com.voiceguard.policy.model.Policy;
import com.voiceguard.policy.model.Severity;

/**
 * Unpersisted violation candidate produced by a deterministic rule or AI evaluator.
 */
public record ViolationCandidate(
        Policy policy,
        Severity severity,
        double confidence,
        int turnIndex,
        SpeakerRole speaker,
        String evidenceQuote,
        String explanation,
        String recommendedAction,
        DetectorSource detectorSource
) {
}
