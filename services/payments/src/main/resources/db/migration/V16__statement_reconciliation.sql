-- Rapprochement avec les relevés de Jèko : les écarts constatés et les passages. Un écart se lit et se traite à la
-- main ; rien ici ne change un paiement. Ajouts seulement, la version précédente du service continue de tourner.

CREATE TABLE payments.statement_gaps (
    id                      uuid        PRIMARY KEY,
    -- Magasin relevé : identifiant de la boutique, ou pays du compte de Butiki.
    account                 text        NOT NULL,
    kind                    text        NOT NULL,
    gap_key                 text        NOT NULL,
    movement                text        NOT NULL,
    reference               text,
    provider_transaction_id text,
    amount                  bigint,
    provider_amount         bigint,
    currency                char(3)     NOT NULL,
    movement_at             timestamptz NOT NULL,
    first_seen_at           timestamptz NOT NULL,
    last_seen_at            timestamptz NOT NULL,
    resolved_at             timestamptz,
    CONSTRAINT uq_statement_gaps UNIQUE (account, kind, gap_key),
    CONSTRAINT ck_statement_gaps_kind CHECK (kind IN ('UNKNOWN_HERE', 'NOT_SUCCEEDED_HERE', 'MISSING_AT_PROVIDER',
        'NOT_SUCCEEDED_AT_PROVIDER', 'AMOUNT', 'DUPLICATE')),
    CONSTRAINT ck_statement_gaps_movement CHECK (movement IN ('PAYMENT', 'TRANSFER'))
);

CREATE INDEX ix_statement_gaps_open ON payments.statement_gaps (account, movement_at) WHERE resolved_at IS NULL;

COMMENT ON TABLE payments.statement_gaps IS
    'Écarts entre les relevés de Jèko et les mouvements de Butiki, sans donnée personnelle ; unités mineures';
COMMENT ON COLUMN payments.statement_gaps.resolved_at IS 'Un relevé lu en entier ne montre plus l''écart';

CREATE TABLE payments.statement_runs (
    id              uuid        PRIMARY KEY,
    started_at      timestamptz NOT NULL,
    finished_at     timestamptz NOT NULL,
    accounts_read   integer     NOT NULL,
    accounts_unread integer     NOT NULL,
    open_gaps       integer     NOT NULL
);

CREATE INDEX ix_statement_runs_finished_at ON payments.statement_runs (finished_at);

CREATE TRIGGER trg_statement_runs_append_only
    BEFORE UPDATE OR DELETE ON payments.statement_runs
    FOR EACH ROW EXECUTE FUNCTION payments.refuse_change();

COMMENT ON TABLE payments.statement_runs IS 'Passages du rapprochement des relevés, en ajout seul';
