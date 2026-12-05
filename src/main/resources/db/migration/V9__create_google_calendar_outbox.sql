
ALTER TABLE appointments
ADD COLUMN google_event_id VARCHAR(255);

CREATE TABLE google_calendar_outbox (
    id UUID PRIMARY KEY,

    appointment_id UUID NOT NULL,
    specialist_id UUID NOT NULL,

    operation VARCHAR(20) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',

    attempts INTEGER NOT NULL DEFAULT 0,
    available_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    locked_at TIMESTAMPTZ,
    processed_at TIMESTAMPTZ,

    last_error TEXT,

    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_google_outbox_appointment
        FOREIGN KEY (appointment_id)
        REFERENCES appointments(id)
        ON DELETE CASCADE,

    CONSTRAINT fk_google_outbox_specialist
        FOREIGN KEY (specialist_id)
        REFERENCES specialists(id)
        ON DELETE CASCADE
);

CREATE INDEX idx_google_outbox_pending
ON google_calendar_outbox(status, available_at);

CREATE INDEX idx_google_outbox_appointment
ON google_calendar_outbox(appointment_id);
