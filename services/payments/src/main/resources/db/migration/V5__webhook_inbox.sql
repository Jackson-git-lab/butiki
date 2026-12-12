-- Webhooks reçus de Jèko, authentifiés, en attente de traitement.

CREATE TABLE payments.webhook_inbox (
    shop_id         uuid        NOT NULL,
    id              uuid        NOT NULL,
    event           text        NOT NULL,
    dedup_key       text        NOT NULL,
    body            jsonb       NOT NULL,
    received_at     timestamptz NOT NULL DEFAULT now(),
    next_attempt_at timestamptz NOT NULL DEFAULT now(),
    processed_at    timestamptz,
    attempts        integer     NOT NULL DEFAULT 0,
    last_error      text,
    CONSTRAINT pk_webhook_inbox PRIMARY KEY (shop_id, id),
    CONSTRAINT uq_webhook_inbox_dedup_key UNIQUE (shop_id, dedup_key)
);

CREATE INDEX ix_webhook_inbox_pending ON payments.webhook_inbox (next_attempt_at) WHERE processed_at IS NULL;
CREATE INDEX ix_webhook_inbox_received_at ON payments.webhook_inbox (received_at);

COMMENT ON TABLE payments.webhook_inbox IS
    'Webhooks à signature vérifiée ; le corps peut contenir le numéro du payeur : purge à 30 jours';
COMMENT ON COLUMN payments.webhook_inbox.dedup_key IS 'SHA-256 du corps brut : un même envoi n''est gardé qu''une fois';
