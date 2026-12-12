-- Réservation du stock : le stock d'un produit (et de ses variantes) est le stock DISPONIBLE ; une commande le
-- décrémente dans sa propre transaction, et ces tables gardent de quoi le rendre (annulation, expiration).
-- Conventions : docs/donnees.md

-- En-tête d'une réservation, une par commande. Sans Row-Level Security, comme l'outbox : la tâche d'expiration
-- lit les réservations de toutes les boutiques, et la table ne contient que des identifiants.
CREATE TABLE catalog.stock_reservations (
    shop_id    uuid        NOT NULL,
    order_id   uuid        NOT NULL,
    status     text        NOT NULL DEFAULT 'ACTIVE',
    expires_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_stock_reservations PRIMARY KEY (shop_id, order_id),
    CONSTRAINT ck_stock_reservations_status CHECK (status IN ('ACTIVE', 'CONSUMED', 'RELEASED', 'EXPIRED'))
);

COMMENT ON TABLE catalog.stock_reservations IS 'Réservations de stock par commande';
COMMENT ON COLUMN catalog.stock_reservations.expires_at IS 'Fin de la réservation (paiement en ligne) ; NULL : sans expiration';

CREATE INDEX ix_stock_reservations_expiry ON catalog.stock_reservations (expires_at)
    WHERE status = 'ACTIVE' AND expires_at IS NOT NULL;

CREATE TRIGGER trg_stock_reservations_updated_at
    BEFORE UPDATE ON catalog.stock_reservations
    FOR EACH ROW EXECUTE FUNCTION catalog.set_updated_at();

-- Quantités réservées. Pas de clé étrangère vers les produits : un produit supprimé ne bloque pas la commande.
CREATE TABLE catalog.stock_reservation_lines (
    shop_id    uuid    NOT NULL,
    order_id   uuid    NOT NULL,
    product_id uuid    NOT NULL,
    variant_id uuid,
    quantity   integer NOT NULL,
    CONSTRAINT uq_stock_reservation_lines UNIQUE NULLS NOT DISTINCT (shop_id, order_id, product_id, variant_id),
    CONSTRAINT fk_stock_reservation_lines_reservations FOREIGN KEY (shop_id, order_id)
        REFERENCES catalog.stock_reservations (shop_id, order_id) ON DELETE CASCADE,
    CONSTRAINT ck_stock_reservation_lines_quantity CHECK (quantity > 0)
);

COMMENT ON TABLE catalog.stock_reservation_lines IS 'Lignes d''une réservation : produit, variante éventuelle, quantité';

ALTER TABLE catalog.stock_reservation_lines ENABLE ROW LEVEL SECURITY;
ALTER TABLE catalog.stock_reservation_lines FORCE ROW LEVEL SECURITY;
CREATE POLICY pol_stock_reservation_lines_isolation ON catalog.stock_reservation_lines
    USING (shop_id = catalog.current_shop_id()) WITH CHECK (shop_id = catalog.current_shop_id());

COMMENT ON COLUMN catalog.products.stock_quantity IS
    'Stock disponible (déjà diminué des réservations) ; avec variantes, somme de leurs stocks';
