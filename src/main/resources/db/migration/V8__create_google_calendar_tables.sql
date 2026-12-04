
CREATE TABLE google_calendar_connections (
    id UUID PRIMARY KEY,

    specialist_id UUID NOT NULL UNIQUE,

    google_email VARCHAR(255),

    calendar_id VARCHAR(255) NOT NULL DEFAULT 'primary',

    access_token_encrypted TEXT NOT NULL,

    refresh_token_encrypted TEXT,

    token_expires_at TIMESTAMPTZ,

    sync_token TEXT,

    channel_id VARCHAR(255),

    channel_resource_id VARCHAR(255),

    channel_expires_at TIMESTAMPTZ,

    connected_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_google_calendar_specialist
        FOREIGN KEY (specialist_id)
        REFERENCES specialists(id)
        ON DELETE CASCADE
);

CREATE TABLE google_oauth_states (
    id UUID PRIMARY KEY,

    specialist_id UUID NOT NULL,

    state_hash VARCHAR(64) NOT NULL UNIQUE,

    expires_at TIMESTAMPTZ NOT NULL,

    used_at TIMESTAMPTZ,

    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_google_oauth_state_specialist
        FOREIGN KEY (specialist_id)
        REFERENCES specialists(id)
        ON DELETE CASCADE
);

CREATE INDEX idx_google_oauth_states_expires_at
    ON google_oauth_states(expires_at);

CREATE INDEX idx_google_calendar_connections_specialist
    ON google_calendar_connections(specialist_id);
