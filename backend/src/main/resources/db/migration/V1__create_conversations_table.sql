CREATE TABLE conversations (
    id UUID PRIMARY KEY,
    external_id VARCHAR(128) NOT NULL,
    agent_id VARCHAR(128) NOT NULL,
    customer_id VARCHAR(128),
    channel VARCHAR(32) NOT NULL,
    status VARCHAR(32) NOT NULL,
    turn_count INTEGER NOT NULL,
    transcript_json TEXT NOT NULL,
    transcript_hash VARCHAR(64) NOT NULL,
    metadata_json TEXT,
    call_started_at TIMESTAMP WITH TIME ZONE,
    call_ended_at TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uk_conversations_external_id UNIQUE (external_id)
);

CREATE INDEX idx_conversations_status ON conversations (status);
CREATE INDEX idx_conversations_agent_id ON conversations (agent_id);
CREATE INDEX idx_conversations_created_at ON conversations (created_at);
