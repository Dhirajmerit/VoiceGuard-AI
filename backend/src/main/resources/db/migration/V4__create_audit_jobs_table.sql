CREATE TABLE audit_jobs (
    id UUID PRIMARY KEY,
    conversation_id UUID NOT NULL,
    status VARCHAR(32) NOT NULL,
    attempt_count INTEGER NOT NULL,
    max_attempts INTEGER NOT NULL,
    queue_name VARCHAR(128) NOT NULL,
    routing_key VARCHAR(128) NOT NULL,
    last_error TEXT,
    queued_at TIMESTAMP WITH TIME ZONE NOT NULL,
    started_at TIMESTAMP WITH TIME ZONE,
    completed_at TIMESTAMP WITH TIME ZONE,
    queue_delay_ms BIGINT,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_audit_jobs_conversation FOREIGN KEY (conversation_id) REFERENCES conversations (id),
    CONSTRAINT uk_audit_jobs_conversation_id UNIQUE (conversation_id)
);

CREATE INDEX idx_audit_jobs_status ON audit_jobs (status);
CREATE INDEX idx_audit_jobs_queued_at ON audit_jobs (queued_at);
