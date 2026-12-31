-- Fermeture d'une boutique par son propriétaire, puis effacement des données d'identité. Aucune boutique n'est fermée
-- avant cette version : les lignes existantes restent telles quelles.

ALTER TABLE shop.shops
    ADD COLUMN closed_at            timestamptz,
    ADD COLUMN payments_settled_at  timestamptz,
    ADD COLUMN closure_announced_at timestamptz,
    ADD COLUMN purge_notified_at    timestamptz,
    ADD COLUMN purged_at            timestamptz,
    ADD CONSTRAINT ck_shops_closed_at CHECK ((status = 'CLOSED') = (closed_at IS NOT NULL)),
    ADD CONSTRAINT ck_shops_purged CHECK (purged_at IS NULL OR (status = 'CLOSED' AND legal IS NULL));

COMMENT ON COLUMN shop.shops.closed_at IS 'Fermeture demandée par le propriétaire ; NULL : boutique ouverte';
COMMENT ON COLUMN shop.shops.payments_settled_at IS 'Confirmation de Paiements : argent soldé, compte effacé';
COMMENT ON COLUMN shop.shops.closure_announced_at IS
    'Dernière publication de commerce.shop.closed, répétée chaque jour tant que Paiements n''a pas confirmé';
COMMENT ON COLUMN shop.shops.purge_notified_at IS 'Avis envoyé au propriétaire avant l''effacement';
COMMENT ON COLUMN shop.shops.purged_at IS 'Identité du vendeur, médias et identité des clients effacés';

CREATE INDEX ix_shops_closed ON shop.shops (closed_at) WHERE status = 'CLOSED' AND purged_at IS NULL;

-- Journal des fermetures, en ajout seul et sans clé étrangère. Sert aussi à rejouer les effacements après une
-- restauration. Aucune donnée personnelle : l'auteur est un identifiant interne.
CREATE TABLE shop.closure_log (
    id               uuid        NOT NULL,
    shop_id          uuid        NOT NULL,
    action           text        NOT NULL,
    reason           text,
    actor_account_id uuid,
    created_at       timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_closure_log PRIMARY KEY (id),
    CONSTRAINT ck_closure_log_action CHECK (action IN ('CLOSED', 'REOPENED', 'PURGED')),
    CONSTRAINT ck_closure_log_reason CHECK (reason IS NULL OR char_length(reason) BETWEEN 3 AND 500)
);

COMMENT ON TABLE shop.closure_log IS 'Fermetures, réouvertures et effacements des boutiques, en ajout seul';

CREATE INDEX ix_closure_log_shop ON shop.closure_log (shop_id, created_at DESC);

CREATE TRIGGER trg_closure_log_append_only
    BEFORE UPDATE OR DELETE ON shop.closure_log
    FOR EACH ROW EXECUTE FUNCTION shop.refuse_change();

ALTER TABLE shop.closure_log ENABLE ROW LEVEL SECURITY;
ALTER TABLE shop.closure_log FORCE ROW LEVEL SECURITY;

CREATE POLICY pol_closure_log_isolation ON shop.closure_log
    USING (shop_id = shop.current_shop_id())
    WITH CHECK (shop_id = shop.current_shop_id());
