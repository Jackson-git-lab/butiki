-- Compte de paiement d'une boutique chez Jèko, et journal de ses changements.
-- Pas de Row-Level Security dans Paiements : shop_id en tête des clés, filtré par chaque requête du service.

CREATE TABLE payments.merchant_accounts (
    shop_id                    uuid        NOT NULL,
    provider                   text        NOT NULL DEFAULT 'JEKO',
    country                    char(2)     NOT NULL,
    business_name              text        NOT NULL,
    status                     text        NOT NULL,
    provider_business_id       text,
    provider_store_id          text,
    api_key_id_enc             bytea,
    api_key_enc                bytea,
    webhook_secret_enc         bytea,
    secret_key_version         integer     NOT NULL,
    fee_catalog_assigned       boolean     NOT NULL DEFAULT false,
    kyc_status                 text,
    kyb_status                 text,
    compliance_verification_id text,
    payout_contact_id          text,
    payout_number_enc          bytea       NOT NULL,
    payout_number_hash         text        NOT NULL,
    payout_number_masked       text        NOT NULL,
    payouts_hold_until         timestamptz,
    kyc_started_at             timestamptz,
    last_checked_at            timestamptz,
    next_check_at              timestamptz,
    locked_until               timestamptz,
    version                    bigint      NOT NULL DEFAULT 0,
    created_at                 timestamptz NOT NULL DEFAULT now(),
    updated_at                 timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_merchant_accounts PRIMARY KEY (shop_id),
    CONSTRAINT uq_merchant_accounts_provider_business_id UNIQUE (provider_business_id),
    CONSTRAINT uq_merchant_accounts_provider_store_id UNIQUE (provider_store_id),
    CONSTRAINT ck_merchant_accounts_provider CHECK (provider = 'JEKO'),
    CONSTRAINT ck_merchant_accounts_status CHECK (status IN
        ('DRAFT', 'ONBOARDED', 'KYC_PENDING', 'KYC_SUBMITTED', 'KYC_FAILED', 'READY', 'SUSPENDED')),
    CONSTRAINT ck_merchant_accounts_ready CHECK (status <> 'READY' OR payout_contact_id IS NOT NULL)
);

CREATE INDEX ix_merchant_accounts_next_check_at ON payments.merchant_accounts (next_check_at)
    WHERE next_check_at IS NOT NULL;

CREATE TRIGGER trg_merchant_accounts_updated_at
    BEFORE UPDATE ON payments.merchant_accounts
    FOR EACH ROW EXECUTE FUNCTION payments.set_updated_at();

COMMENT ON TABLE payments.merchant_accounts IS
    'Un compte par boutique ; aucune donnée d''identité du commerçant n''est gardée';
COMMENT ON COLUMN payments.merchant_accounts.api_key_enc IS
    'Clé plateforme du marchand, AES-256-GCM, liée à la boutique et à la colonne';
COMMENT ON COLUMN payments.merchant_accounts.webhook_secret_enc IS
    'Secret de signature des webhooks de ce marchand, chiffré de la même façon';
COMMENT ON COLUMN payments.merchant_accounts.secret_key_version IS
    'Version de la clé maître de toutes les valeurs chiffrées de la ligne';
COMMENT ON COLUMN payments.merchant_accounts.locked_until IS
    'Réservation de la ligne pendant les appels à Jèko';

CREATE TABLE payments.merchant_account_changes (
    shop_id          uuid        NOT NULL,
    position         integer     NOT NULL,
    kind             text        NOT NULL,
    from_value       text,
    to_value         text,
    actor_account_id uuid,
    at               timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_merchant_account_changes PRIMARY KEY (shop_id, position),
    CONSTRAINT ck_merchant_account_changes_kind CHECK (kind IN ('STATUS', 'PAYOUT_NUMBER'))
);

CREATE FUNCTION payments.refuse_change() RETURNS trigger
    LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'La table % est en ajout seul', TG_TABLE_NAME;
END;
$$;

CREATE TRIGGER trg_merchant_account_changes_append_only
    BEFORE UPDATE OR DELETE ON payments.merchant_account_changes
    FOR EACH ROW EXECUTE FUNCTION payments.refuse_change();

COMMENT ON TABLE payments.merchant_account_changes IS
    'Qui a changé quoi sur un compte marchand ; numéros masqués seulement';
COMMENT ON COLUMN payments.merchant_account_changes.actor_account_id IS 'NULL : changement fait par le système';
