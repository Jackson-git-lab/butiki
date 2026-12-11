-- Création de commande : adresse de livraison, consentement SMS, clé d'idempotence et numéros de commande.
-- Les colonnes sont facultatives : les commandes déjà enregistrées n'ont ni adresse ni clé.

ALTER TABLE orders.orders
    ADD COLUMN idempotency_key     uuid,
    ADD COLUMN request_hash        text,
    ADD COLUMN delivery_method     text,
    ADD COLUMN delivery_area       text,
    ADD COLUMN delivery_district   text,
    ADD COLUMN delivery_landmark   text,
    ADD COLUMN delivery_zone_name  text,
    ADD COLUMN delivery_delay      text,
    ADD COLUMN sms_marketing_consent boolean NOT NULL DEFAULT false;

ALTER TABLE orders.orders
    ADD CONSTRAINT uq_orders_shop_id_idempotency_key UNIQUE (shop_id, idempotency_key),
    ADD CONSTRAINT ck_orders_delivery_method CHECK (delivery_method IN ('HOME', 'PICKUP')),
    ADD CONSTRAINT ck_orders_home_address CHECK (delivery_method IS DISTINCT FROM 'HOME'
        OR (delivery_area IS NOT NULL AND delivery_district IS NOT NULL));

COMMENT ON COLUMN orders.orders.idempotency_key IS
    'Clé envoyée par le client à la création : un même envoi répété ne crée qu''une commande';
COMMENT ON COLUMN orders.orders.request_hash IS
    'Empreinte du contenu de la demande, pour distinguer un renvoi d''une clé réutilisée avec un autre contenu';
COMMENT ON COLUMN orders.orders.delivery_area IS 'Commune de livraison';
COMMENT ON COLUMN orders.orders.delivery_landmark IS 'Repère donné au livreur (facultatif)';

-- Dernier numéro attribué par boutique ; la première commande reçoit 1001.
CREATE TABLE orders.order_number_counters (
    shop_id    uuid   NOT NULL,
    last_value bigint NOT NULL,
    CONSTRAINT pk_order_number_counters PRIMARY KEY (shop_id)
);

COMMENT ON TABLE orders.order_number_counters IS 'Compteur des numéros de commande, un par boutique';

ALTER TABLE orders.order_number_counters ENABLE ROW LEVEL SECURITY;
ALTER TABLE orders.order_number_counters FORCE ROW LEVEL SECURITY;
CREATE POLICY pol_order_number_counters_isolation ON orders.order_number_counters
    USING (shop_id = orders.current_shop_id()) WITH CHECK (shop_id = orders.current_shop_id());
