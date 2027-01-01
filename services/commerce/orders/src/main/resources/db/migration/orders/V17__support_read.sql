-- Vue support : l'équipe de la plateforme retrouve une commande dans toutes les boutiques, en lecture seule, et chaque
-- recherche et chaque lecture est journalisée. Décisions : ADR 0025. Conventions : docs/donnees.md

CREATE FUNCTION orders.platform_read() RETURNS boolean
    LANGUAGE sql STABLE AS $$
SELECT coalesce(current_setting('app.platform_read', true), '') = 'on'
$$;

COMMENT ON FUNCTION orders.platform_read() IS
    'Vrai quand la transaction a demandé la lecture de toutes les boutiques (administration de la plateforme)';

-- En lecture seule : écrire reste réservé à la boutique courante. Les lignes et l'historique d'une commande se lisent
-- dans le contexte de sa boutique.
CREATE POLICY pol_orders_platform_read ON orders.orders
    FOR SELECT
    USING (orders.platform_read());

CREATE FUNCTION orders.refuse_change() RETURNS trigger
    LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'orders.% est en ajout seul : % refusé', TG_TABLE_NAME, TG_OP;
END;
$$;

-- Sans clé étrangère, pour survivre à la boutique et à la commande. Ni nom, ni numéro : la recherche est gardée sous
-- forme d'empreinte.
CREATE TABLE orders.support_access_log (
    id                 uuid        NOT NULL,
    actor_account_id   uuid        NOT NULL,
    action             text        NOT NULL,
    shop_id            uuid,
    order_id           uuid,
    search_fingerprint text,
    created_at         timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_support_access_log PRIMARY KEY (id),
    CONSTRAINT ck_support_access_log_action CHECK (action IN ('SEARCH', 'VIEW')),
    CONSTRAINT ck_support_access_log_target CHECK (
        (action = 'SEARCH' AND search_fingerprint IS NOT NULL AND order_id IS NULL)
        OR (action = 'VIEW' AND shop_id IS NOT NULL AND order_id IS NOT NULL AND search_fingerprint IS NULL))
);

COMMENT ON TABLE orders.support_access_log IS
    'Recherches et lectures de commandes par l''équipe, en ajout seul (un déclencheur refuse UPDATE et DELETE)';
COMMENT ON COLUMN orders.support_access_log.search_fingerprint IS
    'HMAC-SHA256 des critères de recherche ; jamais le numéro de téléphone en clair';

CREATE INDEX ix_support_access_log_actor ON orders.support_access_log (actor_account_id, created_at DESC);

CREATE TRIGGER trg_support_access_log_append_only
    BEFORE UPDATE OR DELETE ON orders.support_access_log
    FOR EACH ROW EXECUTE FUNCTION orders.refuse_change();

-- Une boutique ne lit pas ce journal : on y ajoute sans boutique courante, on le relit seulement côté plateforme.
ALTER TABLE orders.support_access_log ENABLE ROW LEVEL SECURITY;
ALTER TABLE orders.support_access_log FORCE ROW LEVEL SECURITY;
CREATE POLICY pol_support_access_log_append ON orders.support_access_log
    FOR INSERT
    WITH CHECK (true);
CREATE POLICY pol_support_access_log_platform_read ON orders.support_access_log
    FOR SELECT
    USING (orders.platform_read());
