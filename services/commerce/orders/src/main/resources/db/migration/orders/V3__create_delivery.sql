-- Livraison : réglages de la boutique, zones et communes couvertes, avec leurs frais.
-- Conventions : docs/donnees.md ; isolation par boutique : Row-Level Security sur chaque table.

CREATE TABLE orders.delivery_settings (
    shop_id                   uuid        NOT NULL,
    pickup_enabled            boolean     NOT NULL DEFAULT true,
    cash_on_delivery_enabled  boolean     NOT NULL DEFAULT false,
    free_shipping_from_amount bigint,
    version                   bigint      NOT NULL DEFAULT 0,
    updated_at                timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_delivery_settings PRIMARY KEY (shop_id),
    CONSTRAINT ck_delivery_settings_free_from_positive
        CHECK (free_shipping_from_amount IS NULL OR free_shipping_from_amount > 0)
);

COMMENT ON TABLE orders.delivery_settings IS
    'Options de livraison d''une boutique ; sans ligne : retrait proposé, pas de paiement à la livraison';
COMMENT ON COLUMN orders.delivery_settings.free_shipping_from_amount IS
    'Livraison offerte à partir de ce montant d''articles ; NULL : jamais offerte';

CREATE TABLE orders.delivery_zones (
    shop_id    uuid        NOT NULL,
    id         uuid        NOT NULL,
    name       text        NOT NULL,
    fee_amount bigint      NOT NULL,
    delay      text        NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_delivery_zones PRIMARY KEY (shop_id, id),
    CONSTRAINT ck_delivery_zones_name_length CHECK (char_length(btrim(name)) BETWEEN 1 AND 60),
    CONSTRAINT ck_delivery_zones_fee_positive CHECK (fee_amount >= 0)
);

COMMENT ON TABLE orders.delivery_zones IS 'Zones de livraison à domicile : même prix pour toutes leurs communes';
COMMENT ON COLUMN orders.delivery_zones.delay IS 'Délai annoncé au client, texte libre (« 24 h »)';

CREATE INDEX ix_delivery_zones_shop_id_created_at ON orders.delivery_zones (shop_id, created_at);

CREATE TABLE orders.delivery_zone_areas (
    shop_id  uuid    NOT NULL,
    zone_id  uuid    NOT NULL,
    position integer NOT NULL,
    name     text    NOT NULL,
    name_key text    NOT NULL,
    CONSTRAINT pk_delivery_zone_areas PRIMARY KEY (shop_id, zone_id, position),
    -- Une commune n'est que dans une zone : son prix de livraison n'est jamais ambigu. Vérifiée au commit :
    -- réordonner les communes d'une zone réécrit les lignes une à une, sans doublon à la fin.
    CONSTRAINT uq_delivery_zone_areas_shop_id_name_key UNIQUE (shop_id, name_key) DEFERRABLE INITIALLY DEFERRED,
    CONSTRAINT fk_delivery_zone_areas_delivery_zones FOREIGN KEY (shop_id, zone_id)
        REFERENCES orders.delivery_zones (shop_id, id) ON DELETE CASCADE
);

COMMENT ON TABLE orders.delivery_zone_areas IS 'Communes ou quartiers couverts par une zone';
COMMENT ON COLUMN orders.delivery_zone_areas.name_key IS
    'Nom comparable : minuscules, sans accents ni espaces en trop (« Port-Bouët » = « port-bouet »)';

CREATE TRIGGER trg_delivery_settings_updated_at
    BEFORE UPDATE ON orders.delivery_settings
    FOR EACH ROW EXECUTE FUNCTION orders.set_updated_at();

ALTER TABLE orders.delivery_settings ENABLE ROW LEVEL SECURITY;
ALTER TABLE orders.delivery_settings FORCE ROW LEVEL SECURITY;
CREATE POLICY pol_delivery_settings_isolation ON orders.delivery_settings
    USING (shop_id = orders.current_shop_id()) WITH CHECK (shop_id = orders.current_shop_id());

ALTER TABLE orders.delivery_zones ENABLE ROW LEVEL SECURITY;
ALTER TABLE orders.delivery_zones FORCE ROW LEVEL SECURITY;
CREATE POLICY pol_delivery_zones_isolation ON orders.delivery_zones
    USING (shop_id = orders.current_shop_id()) WITH CHECK (shop_id = orders.current_shop_id());

ALTER TABLE orders.delivery_zone_areas ENABLE ROW LEVEL SECURITY;
ALTER TABLE orders.delivery_zone_areas FORCE ROW LEVEL SECURITY;
CREATE POLICY pol_delivery_zone_areas_isolation ON orders.delivery_zone_areas
    USING (shop_id = orders.current_shop_id()) WITH CHECK (shop_id = orders.current_shop_id());
