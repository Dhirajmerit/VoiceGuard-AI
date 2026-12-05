package com.voiceguard.audit.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.voiceguard.audit.model.AuditStatus;
import com.voiceguard.audit.model.AuditVerdict;
import com.voiceguard.audit.model.ReviewDecision;
import com.voiceguard.policy.model.Severity;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Full audit report including policy snapshot, violations with evidence, and event history.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record AuditResponse(
        UUID id,
        UUID conversationId,
        String externalId,
        String agentId,
        AuditStatus status,
        AuditVerdict verdict,
        int riskScore,
        Severity highestSeverity,
        int violationCount,
        String policyVersionDigest,
        List<PolicySnapshotEntry> policiesEvaluated,
        String summary,
        String failureReason,
        List<ViolationResponse> violations,
        List<AuditEventResponse> events,
        String reviewedBy,
        ReviewDecision reviewDecision,
        String reviewNotes,
        OffsetDateTime reviewedAt,
        OffsetDateTime evaluatedAt,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {
}
