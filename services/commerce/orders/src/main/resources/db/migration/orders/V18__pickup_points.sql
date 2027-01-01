-- Points de retrait d'une boutique (offre Business), et leur copie sur la commande : modifier ou supprimer un point
-- ensuite ne change pas une commande déjà passée.

CREATE TABLE orders.pickup_points (
    shop_id     uuid        NOT NULL,
    id          uuid        NOT NULL,
    name        text        NOT NULL,
    area        text,
    address     text        NOT NULL,
    hours       text,
    phone       text,
    active      boolean     NOT NULL DEFAULT true,
    position    integer     NOT NULL,
    version     bigint      NOT NULL DEFAULT 0,
    created_at  timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_pickup_points PRIMARY KEY (shop_id, id),
    CONSTRAINT ck_pickup_points_name_length CHECK (char_length(btrim(name)) BETWEEN 1 AND 60),
    CONSTRAINT ck_pickup_points_area_length CHECK (char_length(area) <= 60),
    CONSTRAINT ck_pickup_points_address_length CHECK (char_length(btrim(address)) BETWEEN 1 AND 200),
    CONSTRAINT ck_pickup_points_hours_length CHECK (char_length(hours) <= 120),
    CONSTRAINT ck_pickup_points_phone_length CHECK (char_length(phone) <= 20)
);

COMMENT ON TABLE orders.pickup_points IS 'Points où le client peut retirer sa commande, dix au plus par boutique';
COMMENT ON COLUMN orders.pickup_points.area IS 'Commune ou quartier';

ALTER TABLE orders.pickup_points ENABLE ROW LEVEL SECURITY;
ALTER TABLE orders.pickup_points FORCE ROW LEVEL SECURITY;
CREATE POLICY pol_pickup_points_isolation ON orders.pickup_points
    USING (shop_id = orders.current_shop_id()) WITH CHECK (shop_id = orders.current_shop_id());

-- Colonnes facultatives, sans clé étrangère : la version précédente continue d'écrire des commandes sans elles.
ALTER TABLE orders.orders
    ADD COLUMN pickup_point_id uuid,
    ADD COLUMN pickup_name     text,
    ADD COLUMN pickup_address  text;

COMMENT ON COLUMN orders.orders.pickup_name IS 'Nom du point de retrait au moment de l''achat';
COMMENT ON COLUMN orders.orders.pickup_address IS 'Adresse du point de retrait au moment de l''achat';
