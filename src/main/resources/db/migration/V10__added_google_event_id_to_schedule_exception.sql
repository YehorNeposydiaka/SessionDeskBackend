ALTER TABLE schedule_exceptions
    ADD COLUMN IF NOT EXISTS google_event_id VARCHAR(255);

CREATE INDEX IF NOT EXISTS idx_schedule_exceptions_google_event
    ON schedule_exceptions (specialist_id, google_event_id);