-- Décisions de l'équipe sur un transfert au sort incertain (BLOCKED / REVIEW_REQUIRED) et relances d'un virement vers
-- Butiki. Ajout seul, sans clé étrangère ni purge : le journal survit à ce qu'il décrit. Ce ne sont que des ajouts,
-- la version précédente du service continue de tourner.

CREATE TABLE payments.transfer_reviews (
    id                   uuid        PRIMARY KEY,
    kind                 text        NOT NULL,
    shop_id              uuid,
    target_id            uuid        NOT NULL,
    decision             text        NOT NULL,
    observed             text,
    reference            text,
    provider_transfer_id text,
    reason               text        NOT NULL,
    actor_id             uuid        NOT NULL,
    actor_ip_hash        bytea,
    created_at           timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT ck_transfer_reviews_kind CHECK (kind IN ('PAYOUT', 'REFUND', 'PLATFORM_PAYOUT')),
    -- Seul un virement vers Butiki n'appartient à aucune boutique.
    CONSTRAINT ck_transfer_reviews_shop CHECK ((kind = 'PLATFORM_PAYOUT') = (shop_id IS NULL)),
    CONSTRAINT ck_transfer_reviews_decision CHECK (decision IN ('CHECK', 'NOT_SENT', 'RETRY')),
    CONSTRAINT ck_transfer_reviews_observed CHECK (observed IN ('SUCCESS', 'PENDING', 'ERROR', 'ABSENT')),
    -- Une relance n'examine aucun transfert ; les autres décisions disent lequel et ce que Jèko a répondu.
    CONSTRAINT ck_transfer_reviews_examined CHECK (
        (decision = 'RETRY') = (observed IS NULL) AND (decision = 'RETRY') = (reference IS NULL)),
    CONSTRAINT ck_transfer_reviews_retry CHECK (decision <> 'RETRY' OR kind = 'PLATFORM_PAYOUT'),
    -- « Jamais parti » n'est accepté que si Jèko ne connaît pas le transfert.
    CONSTRAINT ck_transfer_reviews_not_sent CHECK (decision <> 'NOT_SENT' OR observed = 'ABSENT'),
    CONSTRAINT ck_transfer_reviews_reason CHECK (char_length(reason) BETWEEN 3 AND 500)
);

CREATE INDEX ix_transfer_reviews_target ON payments.transfer_reviews (kind, target_id, created_at);
-- Retrouver la décision contredite par un webhook tardif.
CREATE INDEX ix_transfer_reviews_reference ON payments.transfer_reviews (reference);

CREATE TRIGGER trg_transfer_reviews_append_only
    BEFORE UPDATE OR DELETE ON payments.transfer_reviews
    FOR EACH ROW EXECUTE FUNCTION payments.refuse_change();

COMMENT ON TABLE payments.transfer_reviews IS
    'Décisions de l''équipe sur les transferts bloqués, en ajout seul, sans donnée personnelle ni purge';
COMMENT ON COLUMN payments.transfer_reviews.observed IS 'Ce que Jèko a répondu pendant la décision ; ABSENT : liste lue en entier sans le trouver';
COMMENT ON COLUMN payments.transfer_reviews.reference IS 'Essai examiné';
COMMENT ON COLUMN payments.transfer_reviews.actor_ip_hash IS 'Empreinte HMAC de l''adresse de l''auteur';

-- Ce qui attend une action.
CREATE INDEX ix_payouts_blocked ON payments.payouts (blocked_reason, created_at) WHERE status = 'BLOCKED';
CREATE INDEX ix_refunds_blocked ON payments.refunds (blocked_reason, created_at) WHERE status = 'BLOCKED';
CREATE INDEX ix_platform_payouts_blocked ON payments.platform_payouts (blocked_reason, created_at)
    WHERE status = 'BLOCKED';

-- Dernier envoi d'un essai, renvois compris : c'est de lui que dépend « jamais parti », pas de la création de l'essai.
-- Un essai ouvert dont l'heure n'a pas été notée prend la dernière modification de sa ligne, jamais antérieure.
ALTER TABLE payments.payout_attempts ADD COLUMN last_sent_at timestamptz;
ALTER TABLE payments.refunds ADD COLUMN last_sent_at timestamptz;
ALTER TABLE payments.platform_payout_attempts ADD COLUMN last_sent_at timestamptz;

UPDATE payments.payout_attempts SET last_sent_at = updated_at WHERE status = 'OPEN' AND maybe_sent;
UPDATE payments.refunds SET last_sent_at = updated_at WHERE reference IS NOT NULL AND maybe_sent;
UPDATE payments.platform_payout_attempts SET last_sent_at = updated_at WHERE status = 'OPEN' AND maybe_sent;

COMMENT ON COLUMN payments.payout_attempts.last_sent_at IS 'Dernier envoi à Jèko, renvois compris';
COMMENT ON COLUMN payments.refunds.last_sent_at IS 'Dernier envoi à Jèko de l''essai ouvert, renvois compris';
COMMENT ON COLUMN payments.platform_payout_attempts.last_sent_at IS 'Dernier envoi à Jèko, renvois compris';
