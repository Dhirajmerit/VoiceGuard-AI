package com.voiceguard.policy.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

/**
 * Versioned, immutable safety policy configuration evaluated against voice transcripts.
 */
@Entity
@Table(
        name = "policies",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_policies_code_version", columnNames = {"policy_code", "version"})
        }
)
public class Policy {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "policy_code", nullable = false, length = 64)
    private String policyCode;

    @Column(name = "version", nullable = false)
    private int version;

    @Column(name = "name", nullable = false, length = 160)
    private String name;

    @Column(name = "description", nullable = false, columnDefinition = "TEXT")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "severity", nullable = false, length = 16)
    private Severity severity;

    @Enumerated(EnumType.STRING)
    @Column(name = "rule_type", nullable = false, length = 48)
    private RuleType ruleType;

    @Column(name = "rule_config_json", nullable = false, columnDefinition = "TEXT")
    private String ruleConfigJson;

    @Column(name = "recommended_action", nullable = false, length = 255)
    private String recommendedAction;

    @Column(name = "active", nullable = false)
    private boolean active;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    protected Policy() {
    }

    public Policy(
            UUID id,
            String policyCode,
            int version,
            String name,
            String description,
            Severity severity,
            RuleType ruleType,
            String ruleConfigJson,
            String recommendedAction,
            boolean active
    ) {
        this.id = id;
        this.policyCode = policyCode;
        this.version = version;
        this.name = name;
        this.description = description;
        this.severity = severity;
        this.ruleType = ruleType;
        this.ruleConfigJson = ruleConfigJson;
        this.recommendedAction = recommendedAction;
        this.active = active;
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

    public String getPolicyCode() {
        return policyCode;
    }

    public int getVersion() {
        return version;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public Severity getSeverity() {
        return severity;
    }

    public RuleType getRuleType() {
        return ruleType;
    }

    public String getRuleConfigJson() {
        return ruleConfigJson;
    }

    public String getRecommendedAction() {
        return recommendedAction;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }
}
