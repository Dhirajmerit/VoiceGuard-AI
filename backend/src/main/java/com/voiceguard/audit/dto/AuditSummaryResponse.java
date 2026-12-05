package com.voiceguard.audit.dto;

import com.voiceguard.audit.model.AuditStatus;
import com.voiceguard.audit.model.AuditVerdict;
import com.voiceguard.audit.model.ReviewDecision;
import com.voiceguard.policy.model.Severity;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Compact audit summary for paginated listing endpoints.
 */
public record AuditSummaryResponse(
        UUID id,
        UUID conversationId,
        String externalId,
        String agentId,
        AuditStatus status,
        AuditVerdict verdict,
        int riskScore,
        Severity highestSeverity,
        int violationCount,
        ReviewDecision reviewDecision,
        OffsetDateTime evaluatedAt,
        OffsetDateTime createdAt
) {
}
