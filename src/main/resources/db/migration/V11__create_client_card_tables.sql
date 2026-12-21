CREATE TABLE client_card_template (
    id UUID PRIMARY KEY,
    specialist_id UUID NOT NULL UNIQUE,
    template_definition JSONB NOT NULL
        DEFAULT '{"sections":[]}'::jsonb,
    created_at TIMESTAMP WITHOUT TIME ZONE NOT NULL
        DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_client_card_template_specialist
        FOREIGN KEY (specialist_id)
        REFERENCES specialists (id)
        ON DELETE CASCADE
);

CREATE TABLE client_card (
    id UUID PRIMARY KEY,
    specialist_client_id UUID NOT NULL UNIQUE,
    answers JSONB NOT NULL DEFAULT '{}'::jsonb,
    template_version INTEGER NOT NULL DEFAULT 1,
    created_at TIMESTAMP WITHOUT TIME ZONE NOT NULL
        DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITHOUT TIME ZONE NOT NULL
        DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_client_card_specialist_client
        FOREIGN KEY (specialist_client_id)
        REFERENCES specialist_clients (id)
        ON DELETE CASCADE,

    CONSTRAINT chk_client_card_template_version
        CHECK (template_version > 0)
);

ALTER TABLE client_card_template
    ADD COLUMN template_version INTEGER NOT NULL DEFAULT 1;