-- Factures d'abonnement : ajout seul, numérotation continue. Décisions : ADR 0023 (point 7).

-- Compteur de numéros, un par préfixe et par année. Table de plateforme, sans Row-Level Security.
CREATE TABLE subscriptions.invoice_counters (
    prefix     text    NOT NULL,
    year       integer NOT NULL,
    next_value bigint  NOT NULL DEFAULT 1,
    CONSTRAINT pk_invoice_counters PRIMARY KEY (prefix, year),
    CONSTRAINT ck_invoice_counters_next CHECK (next_value >= 1)
);

COMMENT ON TABLE subscriptions.invoice_counters IS
    'Prochain numéro de facture par préfixe et année, pris dans la transaction de l''émission : pas de trou, pas de doublon';

CREATE TABLE subscriptions.invoices (
    shop_id      uuid        NOT NULL,
    id           uuid        NOT NULL,
    number       text        NOT NULL,
    charge_id    uuid        NOT NULL,
    payment_id   uuid,
    credit       boolean     NOT NULL DEFAULT false,
    issued_at    timestamptz NOT NULL,
    period_start timestamptz,
    period_end   timestamptz,
    seller       jsonb       NOT NULL,
    buyer        jsonb       NOT NULL,
    lines        jsonb       NOT NULL,
    total_amount bigint      NOT NULL,
    currency     char(3)     NOT NULL,
    pdf_key      text,
    pdf_sha256   char(64),
    pdf_size     bigint,
    created_at   timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_invoices PRIMARY KEY (shop_id, id),
    CONSTRAINT uq_invoices_number UNIQUE (number),
    CONSTRAINT uq_invoices_payment UNIQUE (payment_id),
    CONSTRAINT fk_invoices_charges FOREIGN KEY (shop_id, charge_id) REFERENCES subscriptions.charges (shop_id, id),
    CONSTRAINT ck_invoices_total CHECK (total_amount >= 0),
    CONSTRAINT ck_invoices_period CHECK (
        credit OR (period_start IS NOT NULL AND period_end IS NOT NULL AND period_end > period_start)),
    CONSTRAINT ck_invoices_pdf CHECK ((pdf_key IS NULL) = (pdf_sha256 IS NULL) AND (pdf_key IS NULL) = (pdf_size IS NULL)),
    CONSTRAINT ck_invoices_pdf_sha256 CHECK (pdf_sha256 ~ '^[0-9a-f]{64}$'),
    CONSTRAINT ck_invoices_pdf_size CHECK (pdf_size > 0)
);

-- Une facture par échéance, sauf les périodes payées d'avance (double paiement) : elles ont leur propre facture,
-- identifiée par le paiement. payment_id est NULL pour une période enregistrée hors ligne.
CREATE UNIQUE INDEX uq_invoices_charge ON subscriptions.invoices (charge_id) WHERE NOT credit;

COMMENT ON TABLE subscriptions.invoices IS
    'Factures d''abonnement, en ajout seul : seule la pose unique de pdf_key, pdf_sha256 et pdf_size est permise';
COMMENT ON COLUMN subscriptions.invoices.credit IS
    'Période payée d''avance (double paiement d''une échéance) : pas de période propre, facturée à part';
COMMENT ON COLUMN subscriptions.invoices.seller IS 'Instantané du vendeur au moment de l''émission';
COMMENT ON COLUMN subscriptions.invoices.buyer IS 'Instantané du client (boutique, contacts) au moment de l''émission';
COMMENT ON COLUMN subscriptions.invoices.lines IS 'Lignes de la facture : libellé et montant, frais de paiement à part';
COMMENT ON COLUMN subscriptions.invoices.pdf_sha256 IS 'Empreinte SHA-256 du PDF rangé dans le compartiment privé';

CREATE INDEX ix_invoices_shop_issued ON subscriptions.invoices (shop_id, issued_at DESC);

-- Refuse DELETE et TRUNCATE ; refuse UPDATE sauf le passage unique de pdf_key, pdf_sha256 et pdf_size de NULL à une valeur
-- (le PDF est écrit après la transaction d'émission). Tout le reste de la ligne doit rester identique.
CREATE FUNCTION subscriptions.guard_invoices() RETURNS trigger
    LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP IN ('DELETE', 'TRUNCATE') THEN
        RAISE EXCEPTION 'subscriptions.invoices est en ajout seul : % refusé', TG_OP;
    END IF;
    IF OLD.pdf_key IS NOT NULL
        OR NEW.pdf_key IS NULL
        OR (to_jsonb(NEW) - 'pdf_key' - 'pdf_sha256' - 'pdf_size') IS DISTINCT FROM
           (to_jsonb(OLD) - 'pdf_key' - 'pdf_sha256' - 'pdf_size') THEN
        RAISE EXCEPTION 'subscriptions.invoices est en ajout seul : UPDATE refusé';
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_invoices_append_only
    BEFORE UPDATE OR DELETE ON subscriptions.invoices
    FOR EACH ROW EXECUTE FUNCTION subscriptions.guard_invoices();

CREATE TRIGGER trg_invoices_no_truncate
    BEFORE TRUNCATE ON subscriptions.invoices
    FOR EACH STATEMENT EXECUTE FUNCTION subscriptions.guard_invoices();

ALTER TABLE subscriptions.invoices ENABLE ROW LEVEL SECURITY;
ALTER TABLE subscriptions.invoices FORCE ROW LEVEL SECURITY;
CREATE POLICY pol_invoices_isolation ON subscriptions.invoices
    USING (shop_id = subscriptions.current_shop_id()) WITH CHECK (shop_id = subscriptions.current_shop_id());

-- Factures dont le PDF n'est pas encore rangé. La tâche de rattrapage parcourt toutes les boutiques : sans
-- Row-Level Security, comme subscriptions.subscriptions ; ni montant ni donnée personnelle.
CREATE TABLE subscriptions.invoice_pdf_backlog (
    shop_id    uuid        NOT NULL,
    invoice_id uuid        NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    attempts   integer     NOT NULL DEFAULT 0,
    next_attempt_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_invoice_pdf_backlog PRIMARY KEY (invoice_id)
);

COMMENT ON TABLE subscriptions.invoice_pdf_backlog IS
    'Factures émises dont le PDF reste à écrire ; la ligne disparaît quand le PDF est rangé. attempts compte les reprises du rattrapage';

CREATE INDEX ix_invoice_pdf_backlog_created ON subscriptions.invoice_pdf_backlog (created_at);
