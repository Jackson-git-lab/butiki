-- Fermeture d'une boutique : l'argent est soldé, puis les clés et le numéro du compte sont effacés. Compatible avec la
-- version précédente du service : aucun compte n'est CLOSED tant que personne ne publie commerce.shop.closed.

ALTER TABLE payments.merchant_accounts
    ADD COLUMN closed_at timestamptz,
    ALTER COLUMN payout_number_enc DROP NOT NULL,
    ALTER COLUMN payout_number_hash DROP NOT NULL,
    ALTER COLUMN payout_number_masked DROP NOT NULL,
    DROP CONSTRAINT ck_merchant_accounts_status,
    ADD CONSTRAINT ck_merchant_accounts_status CHECK (status IN
        ('DRAFT', 'ONBOARDED', 'KYC_PENDING', 'KYC_SUBMITTED', 'KYC_FAILED', 'READY', 'SUSPENDED', 'CLOSED')),
    ADD CONSTRAINT ck_merchant_accounts_closed_at CHECK ((status = 'CLOSED') = (closed_at IS NOT NULL)),
    ADD CONSTRAINT ck_merchant_accounts_erased CHECK (status <> 'CLOSED'
        OR (api_key_id_enc IS NULL AND api_key_enc IS NULL AND webhook_secret_enc IS NULL
            AND payout_number_enc IS NULL)),
    ADD CONSTRAINT ck_merchant_accounts_payout_number CHECK (status = 'CLOSED'
        OR (payout_number_enc IS NOT NULL AND payout_number_hash IS NOT NULL AND payout_number_masked IS NOT NULL));

ALTER TABLE payments.payout_number_changes
    ALTER COLUMN new_number_enc DROP NOT NULL,
    ALTER COLUMN new_number_hash DROP NOT NULL,
    ALTER COLUMN new_number_masked DROP NOT NULL,
    ADD CONSTRAINT ck_payout_number_changes_erased CHECK (new_number_enc IS NOT NULL
        OR status IN ('CANCELLED', 'APPLIED'));

CREATE TABLE payments.account_closures (
    shop_id         uuid        NOT NULL,
    requested_at    timestamptz NOT NULL,
    next_attempt_at timestamptz NOT NULL,
    completed_at    timestamptz,
    CONSTRAINT pk_account_closures PRIMARY KEY (shop_id)
);

CREATE INDEX ix_account_closures_due ON payments.account_closures (next_attempt_at) WHERE completed_at IS NULL;

COMMENT ON TABLE payments.account_closures IS
    'Boutiques fermées dont le compte de paiement est à solder, puis à effacer ; une ligne aussi sans compte';
COMMENT ON COLUMN payments.merchant_accounts.closed_at IS
    'Clés et numéro effacés à cette date ; l''empreinte du numéro est gardée encore trois ans';
