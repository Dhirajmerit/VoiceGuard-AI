package com.voiceguard.audit.model;

import com.voiceguard.conversation.model.Conversation;
import com.voiceguard.policy.model.Severity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

/**
 * Audit evaluation record associated 1:1 with a {@link Conversation}, preserving the evaluated policy snapshot (INV-06).
 */
@Entity
@Table(
        name = "audits",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_audits_conversation_id", columnNames = "conversation_id")
        }
)
public class Audit {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "conversation_id", nullable = false, updatable = false)
    private Conversation conversation;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 24)
    private AuditStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "verdict", nullable = false, length = 32)
    private AuditVerdict verdict;

    @Column(name = "risk_score", nullable = false)
    private int riskScore;

    @Enumerated(EnumType.STRING)
    @Column(name = "highest_severity", nullable = false, length = 16)
    private Severity highestSeverity;

    @Column(name = "violation_count", nullable = false)
    private int violationCount;

    @Column(name = "policy_snapshot_json", nullable = false, columnDefinition = "TEXT")
    private String policySnapshotJson;

    @Column(name = "policy_version_digest", nullable = false, length = 64)
    private String policyVersionDigest;

    @Column(name = "summary", columnDefinition = "TEXT")
    private String summary;

    @Column(name = "failure_reason", columnDefinition = "TEXT")
    private String failureReason;

    @Column(name = "reviewed_by", length = 128)
    private String reviewedBy;

    @Enumerated(EnumType.STRING)
    @Column(name = "review_decision", length = 32)
    private ReviewDecision reviewDecision;

    @Column(name = "review_notes", columnDefinition = "TEXT")
    private String reviewNotes;

    @Column(name = "reviewed_at")
    private OffsetDateTime reviewedAt;

    @Column(name = "evaluated_at")
    private OffsetDateTime evaluatedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    protected Audit() {
    }

    public Audit(
            UUID id,
            Conversation conversation,
            AuditStatus status,
            AuditVerdict verdict,
            int riskScore,
            Severity highestSeverity,
            int violationCount,
            String policySnapshotJson,
            String policyVersionDigest
    ) {
        this.id = id;
        this.conversation = conversation;
        this.status = status;
        this.verdict = verdict;
        this.riskScore = riskScore;
        this.highestSeverity = highestSeverity;
        this.violationCount = violationCount;
        this.policySnapshotJson = policySnapshotJson;
        this.policyVersionDigest = policyVersionDigest;
    }

    @PrePersist
    void onCreate() {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        if (this.id == null) {
            this.id = UUID.randomUUID();
        }
        if (this.createdAt == null) {
            this.createdAt = now;
        }
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = OffsetDateTime.now(ZoneOffset.UTC);
    }

    public UUID getId() {
        return id;
    }

    public Conversation getConversation() {
        return conversation;
    }

    public AuditStatus getStatus() {
        return status;
    }

    public void setStatus(AuditStatus status) {
        this.status = status;
    }

    public AuditVerdict getVerdict() {
        return verdict;
    }

    public void setVerdict(AuditVerdict verdict) {
        this.verdict = verdict;
    }

    public int getRiskScore() {
        return riskScore;
    }

    public void setRiskScore(int riskScore) {
        this.riskScore = riskScore;
    }

    public Severity getHighestSeverity() {
        return highestSeverity;
    }

    public void setHighestSeverity(Severity highestSeverity) {
        this.highestSeverity = highestSeverity;
    }

    public int getViolationCount() {
        return violationCount;
    }

    public void setViolationCount(int violationCount) {
        this.violationCount = violationCount;
    }

    public String getPolicySnapshotJson() {
        return policySnapshotJson;
    }

    public void setPolicySnapshotJson(String policySnapshotJson) {
        this.policySnapshotJson = policySnapshotJson;
    }

    public String getPolicyVersionDigest() {
        return policyVersionDigest;
    }

    public void setPolicyVersionDigest(String policyVersionDigest) {
        this.policyVersionDigest = policyVersionDigest;
    }

    public String getSummary() {
        return summary;
    }

    public void setSummary(String summary) {
        this.summary = summary;
    }

    public String getFailureReason() {
        return failureReason;
    }

    public void setFailureReason(String failureReason) {
        this.failureReason = failureReason;
    }

    public String getReviewedBy() {
        return reviewedBy;
    }

    public ReviewDecision getReviewDecision() {
        return reviewDecision;
    }

    public String getReviewNotes() {
        return reviewNotes;
    }

    public OffsetDateTime getReviewedAt() {
        return reviewedAt;
    }

    public void recordHumanReview(String reviewedBy, ReviewDecision decision, String notes, OffsetDateTime reviewedAt) {
        this.reviewedBy = reviewedBy;
        this.reviewDecision = decision;
        this.reviewNotes = notes;
        this.reviewedAt = reviewedAt;
    }

    public OffsetDateTime getEvaluatedAt() {
        return evaluatedAt;
    }

    public void setEvaluatedAt(OffsetDateTime evaluatedAt) {
        this.evaluatedAt = evaluatedAt;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }
}
