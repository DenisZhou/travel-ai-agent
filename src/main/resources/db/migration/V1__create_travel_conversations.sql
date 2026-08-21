CREATE TABLE travel_conversation (
    id UUID PRIMARY KEY,
    stage VARCHAR(32) NOT NULL,
    requirement JSONB,
    last_result JSONB,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE travel_message (
    id BIGSERIAL PRIMARY KEY,
    conversation_id UUID NOT NULL REFERENCES travel_conversation(id) ON DELETE CASCADE,
    role VARCHAR(16) NOT NULL,
    message_type VARCHAR(32) NOT NULL,
    content TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_travel_message_conversation_id_id
    ON travel_message(conversation_id, id);
