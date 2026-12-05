CREATE TABLE policies (
    id UUID PRIMARY KEY,
    policy_code VARCHAR(64) NOT NULL,
    version INTEGER NOT NULL,
    name VARCHAR(160) NOT NULL,
    description TEXT NOT NULL,
    severity VARCHAR(16) NOT NULL,
    rule_type VARCHAR(48) NOT NULL,
    rule_config_json TEXT NOT NULL,
    recommended_action VARCHAR(255) NOT NULL,
    active BOOLEAN NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uk_policies_code_version UNIQUE (policy_code, version)
);

CREATE INDEX idx_policies_active ON policies (active);
CREATE INDEX idx_policies_code ON policies (policy_code);

CREATE TABLE audits (
    id UUID PRIMARY KEY,
    conversation_id UUID NOT NULL,
    status VARCHAR(24) NOT NULL,
    verdict VARCHAR(32) NOT NULL,
    risk_score INTEGER NOT NULL,
    highest_severity VARCHAR(16) NOT NULL,
    violation_count INTEGER NOT NULL,
    policy_snapshot_json TEXT NOT NULL,
    policy_version_digest VARCHAR(64) NOT NULL,
    summary TEXT,
    failure_reason TEXT,
    reviewed_by VARCHAR(128),
    review_decision VARCHAR(32),
    review_notes TEXT,
    reviewed_at TIMESTAMP WITH TIME ZONE,
    evaluated_at TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_audits_conversation FOREIGN KEY (conversation_id) REFERENCES conversations (id),
    CONSTRAINT uk_audits_conversation_id UNIQUE (conversation_id)
);

CREATE INDEX idx_audits_status ON audits (status);
CREATE INDEX idx_audits_verdict ON audits (verdict);
CREATE INDEX idx_audits_highest_severity ON audits (highest_severity);
CREATE INDEX idx_audits_created_at ON audits (created_at);

CREATE TABLE violations (
    id UUID PRIMARY KEY,
    audit_id UUID NOT NULL,
    policy_id UUID NOT NULL,
    policy_code VARCHAR(64) NOT NULL,
    policy_version INTEGER NOT NULL,
    severity VARCHAR(16) NOT NULL,
    confidence DOUBLE PRECISION NOT NULL,
    turn_index INTEGER NOT NULL,
    speaker VARCHAR(32) NOT NULL,
    evidence_quote TEXT NOT NULL,
    explanation TEXT NOT NULL,
    recommended_action VARCHAR(255) NOT NULL,
    detector_source VARCHAR(32) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_violations_audit FOREIGN KEY (audit_id) REFERENCES audits (id),
    CONSTRAINT fk_violations_policy FOREIGN KEY (policy_id) REFERENCES policies (id),
    CONSTRAINT chk_violations_evidence_non_empty CHECK (length(trim(evidence_quote)) > 0),
    CONSTRAINT chk_violations_turn_index_non_neg CHECK (turn_index >= 0)
);

CREATE INDEX idx_violations_audit_id ON violations (audit_id);
CREATE INDEX idx_violations_policy_id ON violations (policy_id);
CREATE INDEX idx_violations_severity ON violations (severity);

CREATE TABLE audit_events (
    id UUID PRIMARY KEY,
    audit_id UUID NOT NULL,
    event_type VARCHAR(48) NOT NULL,
    actor VARCHAR(128) NOT NULL,
    details_json TEXT,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_audit_events_audit FOREIGN KEY (audit_id) REFERENCES audits (id)
);

CREATE INDEX idx_audit_events_audit_id ON audit_events (audit_id);
CREATE INDEX idx_audit_events_created_at ON audit_events (created_at);
