package com.voiceguard.audit.dto;

import com.voiceguard.audit.model.DetectorSource;
import com.voiceguard.conversation.model.SpeakerRole;
import com.voiceguard.policy.model.Severity;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Evidence-backed policy violation resource.
 */
public record ViolationResponse(
        UUID id,
        UUID auditId,
        UUID policyId,
        String policyCode,
        int policyVersion,
        Severity severity,
        double confidence,
        int turnIndex,
        SpeakerRole speaker,
        String evidenceQuote,
        String explanation,
        String recommendedAction,
        DetectorSource detectorSource,
        OffsetDateTime createdAt
) {
}
