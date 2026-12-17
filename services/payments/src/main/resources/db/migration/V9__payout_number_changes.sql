-- Changement du numéro Wave d'une boutique : demande, code, retenue, puis application ou annulation.

CREATE TABLE payments.payout_number_changes (
    shop_id           uuid        NOT NULL,
    id                uuid        NOT NULL,
    new_number_enc    bytea       NOT NULL,
    secret_key_version integer    NOT NULL,
    new_number_hash   text        NOT NULL,
    new_number_masked text        NOT NULL,
    status            text        NOT NULL,
    actor_account_id  uuid        NOT NULL,
    confirmed_at      timestamptz,
    effective_at      timestamptz,
    cancel_token_hash text,
    -- Annulé sans connexion, par le lien de l'alerte : compte dans la limite hebdomadaire.
    cancelled_by_link boolean     NOT NULL DEFAULT false,
    created_at        timestamptz NOT NULL DEFAULT now(),
    updated_at        timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_payout_number_changes PRIMARY KEY (shop_id, id),
    CONSTRAINT ck_payout_number_changes_status CHECK (status IN
        ('AWAITING_CODE', 'CONFIRMED', 'CANCELLED', 'APPLIED'))
);

-- Une seule demande ouverte par boutique.
CREATE UNIQUE INDEX uq_payout_number_changes_open ON payments.payout_number_changes (shop_id)
    WHERE status IN ('AWAITING_CODE', 'CONFIRMED');

CREATE INDEX ix_payout_number_changes_due ON payments.payout_number_changes (effective_at)
    WHERE status = 'CONFIRMED';

CREATE TRIGGER trg_payout_number_changes_updated_at
    BEFORE UPDATE ON payments.payout_number_changes
    FOR EACH ROW EXECUTE FUNCTION payments.set_updated_at();

ALTER TABLE payments.merchant_account_changes
    DROP CONSTRAINT ck_merchant_account_changes_kind,
    ADD CONSTRAINT ck_merchant_account_changes_kind CHECK (kind IN
        ('STATUS', 'PAYOUT_NUMBER', 'PAYOUT_NUMBER_REQUESTED', 'PAYOUT_NUMBER_CANCELLED'));
