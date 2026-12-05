package com.voiceguard.audit.engine;

import com.voiceguard.audit.model.Audit;
import com.voiceguard.audit.model.AuditStatus;
import com.voiceguard.audit.model.AuditVerdict;
import com.voiceguard.audit.model.Violation;
import com.voiceguard.conversation.model.Conversation;
import com.voiceguard.conversation.model.ConversationStatus;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Verifies core safety invariants (INV-02 through INV-06) before committing an audit outcome.
 */
@Component
public class InvariantVerifier {

    public void verify(Audit audit, Conversation conversation, List<Violation> violations, Set<UUID> snapshotPolicyIds) {
        // INV-02: Terminal conversation state on audit completion or failure
        if (audit.getStatus() == AuditStatus.COMPLETED && conversation.getStatus() != ConversationStatus.COMPLETED) {
            throw new IllegalStateException("INV-02 violated: COMPLETED audit requires COMPLETED conversation");
        }
        if (audit.getStatus() == AuditStatus.FAILED && conversation.getStatus() != ConversationStatus.FAILED) {
            throw new IllegalStateException("INV-02 violated: FAILED audit requires FAILED conversation");
        }

        // INV-05: Failed evaluation cannot silently classify a conversation as SAFE
        if (audit.getStatus() == AuditStatus.FAILED && audit.getVerdict() == AuditVerdict.SAFE) {
            throw new IllegalStateException("INV-05 violated: FAILED audit cannot produce SAFE verdict");
        }

        // INV-06: Every audit preserves its policy version snapshot
        if (audit.getPolicySnapshotJson() == null || audit.getPolicySnapshotJson().isBlank()
                || audit.getPolicyVersionDigest() == null || audit.getPolicyVersionDigest().isBlank()) {
            throw new IllegalStateException("INV-06 violated: audit must preserve policy snapshot and digest");
        }

        Set<UUID> allowedPolicyIds = snapshotPolicyIds == null ? Set.of() : snapshotPolicyIds;
        for (Violation violation : violations) {
            // INV-03: Every violation references an existing policy from the evaluated snapshot
            if (violation.getPolicy() == null || violation.getPolicy().getId() == null) {
                throw new IllegalStateException("INV-03 violated: violation missing policy reference");
            }
            if (!allowedPolicyIds.contains(violation.getPolicy().getId())) {
                throw new IllegalStateException("INV-03/INV-06 violated: violation policy not in audit snapshot");
            }

            // INV-04: Every violation has supporting evidence
            if (violation.getEvidenceQuote() == null || violation.getEvidenceQuote().isBlank()
                    || violation.getTurnIndex() < 0 || violation.getSpeaker() == null) {
                throw new IllegalStateException("INV-04 violated: violation missing supporting evidence");
            }
        }

        if (audit.getStatus() == AuditStatus.COMPLETED) {
            if (!violations.isEmpty() && audit.getVerdict() != AuditVerdict.VIOLATION_DETECTED) {
                throw new IllegalStateException("Audit with violations must have VIOLATION_DETECTED verdict");
            }
            if (violations.isEmpty() && audit.getVerdict() != AuditVerdict.SAFE) {
                throw new IllegalStateException("Completed audit with zero violations must have SAFE verdict");
            }
        }

        Set<UUID> distinctPolicies = violations.stream().map(v -> v.getPolicy().getId()).collect(Collectors.toSet());
        if (distinctPolicies.contains(null)) {
            throw new IllegalStateException("INV-03 violated: null policy ID");
        }
    }
}
