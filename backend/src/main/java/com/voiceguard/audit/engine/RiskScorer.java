package com.voiceguard.audit.engine;

import com.voiceguard.audit.model.AuditVerdict;
import com.voiceguard.audit.model.Violation;
import com.voiceguard.policy.model.Severity;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Computes deterministic risk score (0..100) and highest severity from audit findings.
 */
@Component
public class RiskScorer {

    public record RiskAssessment(int riskScore, Severity highestSeverity) {
    }

    public RiskAssessment score(AuditVerdict verdict, List<Violation> violations) {
        if (verdict == AuditVerdict.INDETERMINATE && violations.isEmpty()) {
            return new RiskAssessment(50, Severity.NONE);
        }
        if (violations.isEmpty()) {
            return new RiskAssessment(0, Severity.NONE);
        }

        Severity highest = Severity.NONE;
        for (Violation v : violations) {
            highest = Severity.max(highest, v.getSeverity());
        }
        int additionalPenalty = Math.max(0, violations.size() - 1) * 10;
        int total = Math.min(100, highest.getRiskPoints() + additionalPenalty);
        return new RiskAssessment(total, highest);
    }
}
