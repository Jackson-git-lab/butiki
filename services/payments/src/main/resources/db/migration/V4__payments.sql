-- Demandes de paiement et leur journal. Comme le reste de Paiements : pas de Row-Level Security, shop_id en tête des
-- clés, filtré par chaque requête du service.

CREATE TABLE payments.payments (
    shop_id                 uuid        NOT NULL,
    id                      uuid        NOT NULL,
    purpose                 text        NOT NULL DEFAULT 'ORDER',
    order_id                uuid        NOT NULL,
    order_number            text        NOT NULL,
    attempt                 integer     NOT NULL,
    method                  text        NOT NULL,
    currency                char(3)     NOT NULL,
    merchant_amount         bigint      NOT NULL,
    fee_amount              bigint      NOT NULL,
    gross_amount            bigint      NOT NULL,
    collection_rate_bps     integer     NOT NULL,
    payout_rate_bps         integer     NOT NULL,
    shop_host               text        NOT NULL,
    reference               text        NOT NULL,
    provider_request_id     text,
    redirect_url            text,
    status                  text        NOT NULL,
    deadline_at             timestamptz NOT NULL,
    expires_at              timestamptz NOT NULL,
    requested_at            timestamptz,
    next_check_at           timestamptz,
    last_checked_at         timestamptz,
    locked_until            timestamptz,
    check_count             integer     NOT NULL DEFAULT 0,
    provider_transaction_id text,
    paid_amount             bigint,
    provider_fee_amount     bigint,
    payer_number_enc        bytea,
    payer_number_hash       text,
    payer_number_masked     text,
    secret_key_version      integer,
    late                    boolean     NOT NULL DEFAULT false,
    failure_reason          text,
    version                 bigint      NOT NULL DEFAULT 0,
    created_at              timestamptz NOT NULL DEFAULT now(),
    updated_at              timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_payments PRIMARY KEY (shop_id, id),
    CONSTRAINT uq_payments_attempt UNIQUE (shop_id, order_id, attempt),
    CONSTRAINT uq_payments_reference UNIQUE (reference),
    CONSTRAINT uq_payments_provider_request_id UNIQUE (provider_request_id),
    CONSTRAINT ck_payments_purpose CHECK (purpose IN ('ORDER', 'SUBSCRIPTION')),
    CONSTRAINT ck_payments_method CHECK (method = 'WAVE'),
    CONSTRAINT ck_payments_amounts CHECK (merchant_amount >= 0 AND fee_amount >= 0
        AND gross_amount > 0 AND gross_amount = merchant_amount + fee_amount),
    CONSTRAINT ck_payments_status CHECK (status IN ('CREATED', 'REQUESTED', 'SUCCEEDED', 'FAILED', 'EXPIRED',
        'REQUEST_FAILED', 'AMOUNT_MISMATCH', 'ABANDONED'))
);

-- Un seul essai actif par commande.
CREATE UNIQUE INDEX uq_payments_active_attempt ON payments.payments (shop_id, order_id)
    WHERE status IN ('CREATED', 'REQUESTED');
-- Le statut public ne connaît que la commande (lien signé).
CREATE INDEX ix_payments_order ON payments.payments (order_id);
CREATE INDEX ix_payments_next_check_at ON payments.payments (next_check_at) WHERE next_check_at IS NOT NULL;
CREATE INDEX ix_payments_payer_number ON payments.payments (created_at) WHERE payer_number_enc IS NOT NULL;

CREATE TRIGGER trg_payments_updated_at
    BEFORE UPDATE ON payments.payments
    FOR EACH ROW EXECUTE FUNCTION payments.set_updated_at();

COMMENT ON TABLE payments.payments IS 'Un essai de paiement d''une commande ; montants en unités mineures';
COMMENT ON COLUMN payments.payments.reference IS 'Repère du paiement chez Jèko, jamais réutilisé';
COMMENT ON COLUMN payments.payments.deadline_at IS 'Après cette date, plus de lien de paiement';
COMMENT ON COLUMN payments.payments.expires_at IS 'Fin de la réservation du stock de la commande';
COMMENT ON COLUMN payments.payments.payer_number_enc IS
    'Numéro du payeur, chiffré, effacé après le délai de remboursement';
COMMENT ON COLUMN payments.payments.locked_until IS 'Réservation de la ligne pendant les appels à Jèko';

CREATE TABLE payments.payment_events (
    shop_id    uuid        NOT NULL,
    payment_id uuid        NOT NULL,
    position   integer     NOT NULL,
    type       text        NOT NULL,
    detail     jsonb       NOT NULL,
    at         timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_payment_events PRIMARY KEY (shop_id, payment_id, position),
    CONSTRAINT fk_payment_events_payment FOREIGN KEY (shop_id, payment_id) REFERENCES payments.payments (shop_id, id)
);

CREATE TRIGGER trg_payment_events_append_only
    BEFORE UPDATE OR DELETE ON payments.payment_events
    FOR EACH ROW EXECUTE FUNCTION payments.refuse_change();

COMMENT ON TABLE payments.payment_events IS
    'Journal des changements de statut, en ajout seul, sans donnée personnelle ; conservé 10 ans';
