-- Reversement du prix au commerçant et ses essais. Comme le reste de Paiements : pas de Row-Level Security, shop_id
-- en tête des clés, filtré par chaque requête du service.

CREATE TABLE payments.payouts (
    shop_id             uuid        NOT NULL,
    id                  uuid        NOT NULL,
    payment_id          uuid        NOT NULL,
    order_id            uuid        NOT NULL,
    order_number        text        NOT NULL,
    amount              bigint      NOT NULL,
    currency            char(3)     NOT NULL,
    status              text        NOT NULL,
    blocked_reason      text,
    attempt_count       integer     NOT NULL DEFAULT 0,
    failure_count       integer     NOT NULL DEFAULT 0,
    check_count         integer     NOT NULL DEFAULT 0,
    next_attempt_at     timestamptz,
    locked_until        timestamptz,
    provider_fee_amount bigint,
    paid_at             timestamptz,
    version             bigint      NOT NULL DEFAULT 0,
    created_at          timestamptz NOT NULL DEFAULT now(),
    updated_at          timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_payouts PRIMARY KEY (shop_id, id),
    CONSTRAINT fk_payouts_payment FOREIGN KEY (shop_id, payment_id) REFERENCES payments.payments (shop_id, id),
    -- Un seul reversement par paiement, et par commande.
    CONSTRAINT uq_payouts_payment UNIQUE (shop_id, payment_id),
    CONSTRAINT uq_payouts_order UNIQUE (shop_id, order_id),
    CONSTRAINT ck_payouts_amount CHECK (amount > 0),
    CONSTRAINT ck_payouts_status CHECK (status IN
        ('PENDING', 'SUBMITTING', 'SUBMITTED', 'UNKNOWN', 'PAID_OUT', 'BLOCKED', 'HOLD', 'CANCELLED')),
    CONSTRAINT ck_payouts_blocked CHECK ((status = 'BLOCKED') = (blocked_reason IS NOT NULL))
);

CREATE INDEX ix_payouts_next_attempt_at ON payments.payouts (next_attempt_at) WHERE next_attempt_at IS NOT NULL;
CREATE INDEX ix_payouts_shop_created_at ON payments.payouts (shop_id, created_at DESC);

CREATE TRIGGER trg_payouts_updated_at
    BEFORE UPDATE ON payments.payouts
    FOR EACH ROW EXECUTE FUNCTION payments.set_updated_at();

COMMENT ON TABLE payments.payouts IS 'Reversement du prix d''une commande payée en ligne ; montants en unités mineures';

CREATE TABLE payments.payout_attempts (
    shop_id              uuid        NOT NULL,
    payout_id            uuid        NOT NULL,
    number               integer     NOT NULL,
    reference            text        NOT NULL,
    contact_id           text        NOT NULL,
    amount               bigint      NOT NULL,
    status               text        NOT NULL,
    maybe_sent           boolean     NOT NULL DEFAULT false,
    provider_transfer_id text,
    error_code           text,
    created_at           timestamptz NOT NULL DEFAULT now(),
    updated_at           timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_payout_attempts PRIMARY KEY (shop_id, payout_id, number),
    CONSTRAINT fk_payout_attempts_payout FOREIGN KEY (shop_id, payout_id) REFERENCES payments.payouts (shop_id, id),
    CONSTRAINT uq_payout_attempts_reference UNIQUE (reference),
    CONSTRAINT ck_payout_attempts_status CHECK (status IN ('OPEN', 'SUCCEEDED', 'FAILED'))
);

-- Pas de nouvel essai tant que le précédent n'est pas connu comme échoué.
CREATE UNIQUE INDEX uq_payout_attempts_not_failed ON payments.payout_attempts (shop_id, payout_id)
    WHERE status <> 'FAILED';

-- Retrouver le reversement désigné par un webhook.
CREATE INDEX ix_payout_attempts_transfer ON payments.payout_attempts (shop_id, provider_transfer_id)
    WHERE provider_transfer_id IS NOT NULL;

CREATE TRIGGER trg_payout_attempts_updated_at
    BEFORE UPDATE ON payments.payout_attempts
    FOR EACH ROW EXECUTE FUNCTION payments.set_updated_at();

COMMENT ON TABLE payments.payout_attempts IS
    'Un ordre de transfert chez Jèko : un essai resté sans réponse est renvoyé à l''identique';
COMMENT ON COLUMN payments.payout_attempts.reference IS 'Repère du transfert chez Jèko, jamais réutilisé';
COMMENT ON COLUMN payments.payout_attempts.maybe_sent IS 'Faux seulement si Jèko n''a sûrement rien reçu';
