-- Remboursements du payeur. Comme le reste de Paiements : pas de Row-Level Security, shop_id en tête des clés, filtré
-- par chaque requête du service.
--
-- Un seul remboursement par paiement : c'est ce qui empêche de rendre deux fois le même argent. Rendu depuis le magasin
-- Jèko de la boutique (TRANSFER_FROM_STORE), il va au numéro du payeur seulement, pour le prix du paiement au plus ;
-- déclaré par le commerçant (DECLARED_BY_MERCHANT), il ne fait que garder la trace de ce qu'il a rendu lui-même.

CREATE TABLE payments.refunds (
    shop_id              uuid        NOT NULL,
    id                   uuid        NOT NULL,
    payment_id           uuid        NOT NULL,
    order_id             uuid        NOT NULL,
    order_number         text        NOT NULL,
    amount               bigint      NOT NULL,
    currency             char(3)     NOT NULL,
    mode                 text        NOT NULL,
    cause                text        NOT NULL,
    status               text        NOT NULL,
    blocked_reason       text,
    declared_on          date,
    -- Essai de transfert ouvert : sa référence est renvoyée telle quelle tant que Jèko n'a pas confirmé l'échec.
    reference            text,
    attempt_started_at   timestamptz,
    contact_id           text,
    maybe_sent           boolean     NOT NULL DEFAULT false,
    provider_transfer_id text,
    provider_fee_amount  bigint,
    attempt_count        integer     NOT NULL DEFAULT 0,
    failure_count        integer     NOT NULL DEFAULT 0,
    check_count          integer     NOT NULL DEFAULT 0,
    next_attempt_at      timestamptz,
    locked_until         timestamptz,
    completed_at         timestamptz,
    version              bigint      NOT NULL DEFAULT 0,
    created_at           timestamptz NOT NULL DEFAULT now(),
    updated_at           timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_refunds PRIMARY KEY (shop_id, id),
    CONSTRAINT fk_refunds_payment FOREIGN KEY (shop_id, payment_id) REFERENCES payments.payments (shop_id, id),
    CONSTRAINT uq_refunds_payment UNIQUE (shop_id, payment_id),
    CONSTRAINT uq_refunds_reference UNIQUE (reference),
    CONSTRAINT ck_refunds_amount CHECK (amount > 0),
    CONSTRAINT ck_refunds_mode CHECK (mode IN ('TRANSFER_FROM_STORE', 'DECLARED_BY_MERCHANT')),
    CONSTRAINT ck_refunds_cause CHECK (cause IN ('ORDER_REFUNDED', 'PAYMENT_DECLINED')),
    CONSTRAINT ck_refunds_status CHECK (status IN
        ('PENDING', 'SUBMITTING', 'SUBMITTED', 'UNKNOWN', 'COMPLETED', 'BLOCKED', 'DECLARED')),
    CONSTRAINT ck_refunds_blocked CHECK ((status = 'BLOCKED') = (blocked_reason IS NOT NULL)),
    -- Une déclaration porte sa date et reste telle quelle ; un transfert n'en a pas.
    CONSTRAINT ck_refunds_declared CHECK ((mode = 'DECLARED_BY_MERCHANT') = (declared_on IS NOT NULL)),
    CONSTRAINT ck_refunds_declared_status CHECK ((mode = 'DECLARED_BY_MERCHANT') = (status = 'DECLARED'))
);

CREATE INDEX ix_refunds_next_attempt_at ON payments.refunds (next_attempt_at) WHERE next_attempt_at IS NOT NULL;
CREATE INDEX ix_refunds_shop_created_at ON payments.refunds (shop_id, created_at DESC);
CREATE INDEX ix_refunds_provider_transfer ON payments.refunds (shop_id, provider_transfer_id)
    WHERE provider_transfer_id IS NOT NULL;

CREATE TRIGGER trg_refunds_updated_at
    BEFORE UPDATE ON payments.refunds
    FOR EACH ROW EXECUTE FUNCTION payments.set_updated_at();

COMMENT ON TABLE payments.refunds IS 'Remboursement du payeur d''une commande ; montants en unités mineures';
COMMENT ON COLUMN payments.refunds.reference IS 'Repère du transfert ouvert chez Jèko, jamais réutilisé ; vide sans essai ouvert';
COMMENT ON COLUMN payments.refunds.maybe_sent IS 'Faux seulement si Jèko n''a sûrement rien reçu';
