ALTER TABLE specialists
    ADD COLUMN telegram_chat_id BIGINT;

ALTER TABLE specialists
    ADD CONSTRAINT uq_specialists_telegram_chat_id UNIQUE (telegram_chat_id);

CREATE TABLE telegram_link_tokens (
    token         VARCHAR(64) PRIMARY KEY,
    specialist_id UUID        NOT NULL REFERENCES specialists (id) ON DELETE CASCADE,
    expires_at    TIMESTAMPTZ NOT NULL
);