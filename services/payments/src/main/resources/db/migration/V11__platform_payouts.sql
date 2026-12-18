-- Virement quotidien des encaissements d'abonnement vers le Wave de Butiki. Comme le reste de Paiements : pas de
-- Row-Level Security ; ces tables appartiennent à la plateforme, aucune n'est rattachée à une boutique sauf les lignes.

-- Contact Wave de Butiki (un par pays). Si le numéro configuré change, le contact n'est recréé qu'après une retenue.
CREATE TABLE payments.platform_accounts (
    country            char(2)     PRIMARY KEY,
    payout_contact_id  text        NOT NULL,
    payout_number_hash text        NOT NULL,
    payouts_hold_until timestamptz,
    version            bigint      NOT NULL DEFAULT 0,
    created_at         timestamptz NOT NULL DEFAULT now(),
    updated_at         timestamptz NOT NULL DEFAULT now()
);

CREATE TRIGGER trg_platform_accounts_updated_at
    BEFORE UPDATE ON payments.platform_accounts
    FOR EACH ROW EXECUTE FUNCTION payments.set_updated_at();

COMMENT ON TABLE payments.platform_accounts IS 'Contact Wave de Butiki, destination unique du virement quotidien';

CREATE TABLE payments.platform_payouts (
    id                  uuid        PRIMARY KEY,
    country             char(2)     NOT NULL,
    business_day        date        NOT NULL,
    chunk               integer     NOT NULL,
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
    -- Deux instances ne créent pas le même virement.
    CONSTRAINT uq_platform_payouts_chunk UNIQUE (country, business_day, chunk),
    CONSTRAINT ck_platform_payouts_amount CHECK (amount > 0),
    CONSTRAINT ck_platform_payouts_status CHECK (status IN
        ('PENDING', 'SUBMITTING', 'SUBMITTED', 'UNKNOWN', 'PAID_OUT', 'BLOCKED')),
    CONSTRAINT ck_platform_payouts_blocked CHECK ((status = 'BLOCKED') = (blocked_reason IS NOT NULL))
);

CREATE INDEX ix_platform_payouts_next_attempt_at ON payments.platform_payouts (next_attempt_at)
    WHERE next_attempt_at IS NOT NULL;

CREATE TRIGGER trg_platform_payouts_updated_at
    BEFORE UPDATE ON payments.platform_payouts
    FOR EACH ROW EXECUTE FUNCTION payments.set_updated_at();

COMMENT ON TABLE payments.platform_payouts IS
    'Virement du jour (ou une part, au plus max-amount) des abonnements encaissés par Butiki ; unités mineures';

CREATE TABLE payments.platform_payout_items (
    payout_id uuid   NOT NULL REFERENCES payments.platform_payouts (id),
    shop_id   uuid   NOT NULL,
    payment_id uuid  NOT NULL,
    amount    bigint NOT NULL,
    CONSTRAINT pk_platform_payout_items PRIMARY KEY (payout_id, shop_id, payment_id),
    CONSTRAINT fk_platform_payout_items_payment FOREIGN KEY (shop_id, payment_id)
        REFERENCES payments.payments (shop_id, id),
    -- Un paiement n'est reversé qu'une fois.
    CONSTRAINT uq_platform_payout_items_payment UNIQUE (shop_id, payment_id),
    CONSTRAINT ck_platform_payout_items_amount CHECK (amount > 0)
);

COMMENT ON TABLE payments.platform_payout_items IS 'Paiements d''abonnement couverts par un virement';

CREATE TABLE payments.platform_payout_attempts (
    payout_id            uuid        NOT NULL REFERENCES payments.platform_payouts (id),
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
    CONSTRAINT pk_platform_payout_attempts PRIMARY KEY (payout_id, number),
    CONSTRAINT uq_platform_payout_attempts_reference UNIQUE (reference),
    CONSTRAINT ck_platform_payout_attempts_status CHECK (status IN ('OPEN', 'SUCCEEDED', 'FAILED'))
);

-- Pas de nouvel essai tant que le précédent n'est pas connu comme échoué.
CREATE UNIQUE INDEX uq_platform_payout_attempts_not_failed ON payments.platform_payout_attempts (payout_id)
    WHERE status <> 'FAILED';

CREATE TRIGGER trg_platform_payout_attempts_updated_at
    BEFORE UPDATE ON payments.platform_payout_attempts
    FOR EACH ROW EXECUTE FUNCTION payments.set_updated_at();

COMMENT ON COLUMN payments.platform_payout_attempts.reference IS 'Repère du transfert chez Jèko, jamais réutilisé';
COMMENT ON COLUMN payments.platform_payout_attempts.maybe_sent IS 'Faux seulement si Jèko n''a sûrement rien reçu';
