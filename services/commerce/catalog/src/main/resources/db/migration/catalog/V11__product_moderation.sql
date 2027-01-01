-- Produits interdits et signalements : retrait d'un produit par l'équipe, signalements des clients et de la détection
-- automatique, journal des décisions. Conventions : docs/donnees.md

-- Nullables ou avec valeur par défaut : la version précédente de l'application continue d'écrire. La seconde contrainte
-- l'empêche de remettre en vente un produit retiré.
ALTER TABLE catalog.products
    ADD COLUMN moderation_status text NOT NULL DEFAULT 'ACTIVE',
    ADD COLUMN moderation_reason text,
    ADD COLUMN moderated_at timestamptz,
    ADD CONSTRAINT ck_products_moderation_status CHECK (moderation_status IN ('ACTIVE', 'REMOVED')),
    ADD CONSTRAINT ck_products_removed_off_sale CHECK (moderation_status <> 'REMOVED' OR status <> 'ACTIVE');

COMMENT ON COLUMN catalog.products.moderation_status IS 'REMOVED : retiré par l''équipe, ne peut pas être remis en vente';
COMMENT ON COLUMN catalog.products.moderation_reason IS 'Motif du retrait, montré au commerçant';

CREATE FUNCTION catalog.platform_read() RETURNS boolean
    LANGUAGE sql STABLE AS $$
SELECT coalesce(current_setting('app.platform_read', true), '') = 'on'
$$;

COMMENT ON FUNCTION catalog.platform_read() IS
    'Vrai quand la transaction a demandé la lecture de toutes les boutiques (administration de la plateforme)';

-- Sans clé étrangère : un signalement peut viser la boutique entière.
CREATE TABLE catalog.product_reports (
    shop_id         uuid        NOT NULL,
    id              uuid        NOT NULL,
    product_id      uuid,
    reason          text        NOT NULL,
    comment         text,
    source          text        NOT NULL,
    matched_word    text,
    ip_fingerprint  text,
    status          text        NOT NULL DEFAULT 'OPEN',
    created_at      timestamptz NOT NULL DEFAULT now(),
    decided_at      timestamptz,
    CONSTRAINT pk_product_reports PRIMARY KEY (shop_id, id),
    CONSTRAINT ck_product_reports_reason CHECK (reason IN
        ('PROHIBITED', 'COUNTERFEIT', 'FRAUD', 'DANGEROUS', 'OFFENSIVE', 'OTHER')),
    CONSTRAINT ck_product_reports_comment_length CHECK (comment IS NULL OR char_length(comment) BETWEEN 1 AND 300),
    CONSTRAINT ck_product_reports_source CHECK (source IN ('CUSTOMER', 'AUTO')),
    CONSTRAINT ck_product_reports_auto CHECK ((source = 'AUTO') = (matched_word IS NOT NULL AND product_id IS NOT NULL)),
    CONSTRAINT ck_product_reports_status CHECK (status IN ('OPEN', 'DISMISSED', 'UPHELD')),
    CONSTRAINT ck_product_reports_decided CHECK ((status = 'OPEN') = (decided_at IS NULL))
);

COMMENT ON TABLE catalog.product_reports IS
    'Signalements d''un produit ou d''une boutique ; commentaire et empreinte effacés 1 an après la décision, ou après l''envoi sans décision';
COMMENT ON COLUMN catalog.product_reports.ip_fingerprint IS 'HMAC-SHA256 de l''adresse IP ; jamais l''adresse';

CREATE UNIQUE INDEX uq_product_reports_auto ON catalog.product_reports (shop_id, product_id, matched_word)
    WHERE source = 'AUTO';
CREATE INDEX ix_product_reports_status ON catalog.product_reports (status, created_at DESC);
CREATE INDEX ix_product_reports_retention ON catalog.product_reports ((coalesce(decided_at, created_at)))
    WHERE comment IS NOT NULL OR ip_fingerprint IS NOT NULL;

ALTER TABLE catalog.product_reports ENABLE ROW LEVEL SECURITY;
ALTER TABLE catalog.product_reports FORCE ROW LEVEL SECURITY;
CREATE POLICY pol_product_reports_isolation ON catalog.product_reports
    USING (shop_id = catalog.current_shop_id()) WITH CHECK (shop_id = catalog.current_shop_id());
CREATE POLICY pol_product_reports_platform_read ON catalog.product_reports
    FOR SELECT
    USING (catalog.platform_read());

CREATE FUNCTION catalog.refuse_change() RETURNS trigger
    LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'catalog.% est en ajout seul : % refusé', TG_TABLE_NAME, TG_OP;
END;
$$;

CREATE TABLE catalog.product_moderation_log (
    shop_id          uuid        NOT NULL,
    id               uuid        NOT NULL,
    product_id       uuid,
    report_id        uuid,
    action           text        NOT NULL,
    reason           text        NOT NULL,
    actor_account_id uuid        NOT NULL,
    created_at       timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_product_moderation_log PRIMARY KEY (shop_id, id),
    CONSTRAINT ck_product_moderation_log_action CHECK (action IN ('DISMISS', 'UPHOLD', 'RESTORE', 'ERASE')),
    CONSTRAINT ck_product_moderation_log_reason CHECK (char_length(reason) BETWEEN 3 AND 500)
);

COMMENT ON TABLE catalog.product_moderation_log IS
    'Décisions de l''équipe sur les signalements et les produits, en ajout seul (un déclencheur refuse UPDATE et DELETE)';

CREATE TRIGGER trg_product_moderation_log_append_only
    BEFORE UPDATE OR DELETE ON catalog.product_moderation_log
    FOR EACH ROW EXECUTE FUNCTION catalog.refuse_change();

ALTER TABLE catalog.product_moderation_log ENABLE ROW LEVEL SECURITY;
ALTER TABLE catalog.product_moderation_log FORCE ROW LEVEL SECURITY;
CREATE POLICY pol_product_moderation_log_isolation ON catalog.product_moderation_log
    USING (shop_id = catalog.current_shop_id()) WITH CHECK (shop_id = catalog.current_shop_id());
CREATE POLICY pol_product_moderation_log_platform_read ON catalog.product_moderation_log
    FOR SELECT
    USING (catalog.platform_read());
