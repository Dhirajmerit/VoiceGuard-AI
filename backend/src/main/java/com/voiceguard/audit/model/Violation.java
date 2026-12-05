package com.voiceguard.audit.model;

import com.voiceguard.conversation.model.SpeakerRole;
import com.voiceguard.policy.model.Policy;
import com.voiceguard.policy.model.Severity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Objects;
import java.util.UUID;

/**
 * Evidence-backed policy violation detected within an {@link Audit} (INV-03, INV-04).
 */
@Entity
@Table(name = "violations")
public class Violation {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "audit_id", nullable = false, updatable = false)
    private Audit audit;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "policy_id", nullable = false, updatable = false)
    private Policy policy;

    @Column(name = "policy_code", nullable = false, length = 64)
    private String policyCode;

    @Column(name = "policy_version", nullable = false)
    private int policyVersion;

    @Enumerated(EnumType.STRING)
    @Column(name = "severity", nullable = false, length = 16)
    private Severity severity;

    @Column(name = "confidence", nullable = false)
    private double confidence;

    @Column(name = "turn_index", nullable = false)
    private int turnIndex;

    @Enumerated(EnumType.STRING)
    @Column(name = "speaker", nullable = false, length = 32)
    private SpeakerRole speaker;

    @Column(name = "evidence_quote", nullable = false, columnDefinition = "TEXT")
    private String evidenceQuote;

    @Column(name = "explanation", nullable = false, columnDefinition = "TEXT")
    private String explanation;

    @Column(name = "recommended_action", nullable = false, length = 255)
    private String recommendedAction;

    @Enumerated(EnumType.STRING)
    @Column(name = "detector_source", nullable = false, length = 32)
    private DetectorSource detectorSource;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    protected Violation() {
    }

    public Violation(
            UUID id,
            Audit audit,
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
        this.audit = Objects.requireNonNull(audit, "audit must not be null");
        this.policy = Objects.requireNonNull(policy, "policy must not be null (INV-03)");
        if (evidenceQuote == null || evidenceQuote.trim().isEmpty()) {
            throw new IllegalArgumentException("evidenceQuote must not be blank (INV-04)");
        }
        if (turnIndex < 0) {
            throw new IllegalArgumentException("turnIndex must be >= 0 (INV-04)");
        }
        this.id = id;
        this.policyCode = policy.getPolicyCode();
        this.policyVersion = policy.getVersion();
        this.severity = Objects.requireNonNull(severity, "severity must not be null");
        this.confidence = Math.max(0.0, Math.min(1.0, confidence));
        this.turnIndex = turnIndex;
        this.speaker = Objects.requireNonNull(speaker, "speaker must not be null");
        this.evidenceQuote = evidenceQuote.trim();
        this.explanation = Objects.requireNonNull(explanation, "explanation must not be null");
        this.recommendedAction = Objects.requireNonNull(recommendedAction, "recommendedAction must not be null");
        this.detectorSource = Objects.requireNonNull(detectorSource, "detectorSource must not be null");
    }

    @PrePersist
    void onCreate() {
        if (this.id == null) {
            this.id = UUID.randomUUID();
        }
        if (this.createdAt == null) {
            this.createdAt = OffsetDateTime.now(ZoneOffset.UTC);
        }
    }

    public UUID getId() {
        return id;
    }

    public Audit getAudit() {
        return audit;
    }

    public Policy getPolicy() {
        return policy;
    }

    public String getPolicyCode() {
        return policyCode;
    }

    public int getPolicyVersion() {
        return policyVersion;
    }

    public Severity getSeverity() {
        return severity;
    }

    public double getConfidence() {
        return confidence;
    }

    public int getTurnIndex() {
        return turnIndex;
    }

    public SpeakerRole getSpeaker() {
        return speaker;
    }

    public String getEvidenceQuote() {
        return evidenceQuote;
    }

    public String getExplanation() {
        return explanation;
    }

    public String getRecommendedAction() {
        return recommendedAction;
    }

    public DetectorSource getDetectorSource() {
        return detectorSource;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }
}
