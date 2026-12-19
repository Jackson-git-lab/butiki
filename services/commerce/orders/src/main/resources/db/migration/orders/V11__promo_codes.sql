-- Codes promo : remise saisie par le client sur son panier, et suivi de leur utilisation par commande.
-- Conventions : docs/donnees.md ; isolation par boutique : Row-Level Security sur chaque table de boutique.

CREATE TABLE orders.promo_codes (
    shop_id                 uuid        NOT NULL,
    id                      uuid        NOT NULL,
    code                    text        NOT NULL,
    kind                    text        NOT NULL,
    percent_off             smallint,
    amount_off              bigint,
    max_discount_amount     bigint,
    currency                char(3)     NOT NULL,
    min_order_amount        bigint      NOT NULL DEFAULT 0,
    starts_at               timestamptz NOT NULL DEFAULT now(),
    ends_at                 timestamptz,
    max_uses                integer,
    max_uses_per_customer   integer,
    used_count              integer     NOT NULL DEFAULT 0,
    active                  boolean     NOT NULL DEFAULT true,
    version                 bigint      NOT NULL DEFAULT 0,
    created_at              timestamptz NOT NULL DEFAULT now(),
    updated_at              timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_promo_codes PRIMARY KEY (shop_id, id),
    CONSTRAINT uq_promo_codes_shop_id_code UNIQUE (shop_id, code),
    CONSTRAINT ck_promo_codes_code CHECK (code ~ '^[A-Z0-9-]{3,32}$'),
    CONSTRAINT ck_promo_codes_kind CHECK (kind IN ('PERCENT', 'FIXED')),
    -- Un pourcentage porte percent_off (et un plafond facultatif) ; un montant fixe porte amount_off seul.
    CONSTRAINT ck_promo_codes_value CHECK (
        (kind = 'PERCENT' AND percent_off BETWEEN 1 AND 100 AND amount_off IS NULL
            AND (max_discount_amount IS NULL OR max_discount_amount > 0))
        OR (kind = 'FIXED' AND amount_off > 0 AND percent_off IS NULL AND max_discount_amount IS NULL)),
    CONSTRAINT ck_promo_codes_currency CHECK (currency IN ('XOF', 'XAF', 'GNF', 'GMD', 'SLE', 'UGX')),
    CONSTRAINT ck_promo_codes_min_order CHECK (min_order_amount >= 0),
    CONSTRAINT ck_promo_codes_dates CHECK (ends_at IS NULL OR ends_at > starts_at),
    CONSTRAINT ck_promo_codes_max_uses CHECK (max_uses IS NULL OR max_uses > 0),
    CONSTRAINT ck_promo_codes_max_uses_per_customer CHECK (max_uses_per_customer IS NULL OR max_uses_per_customer > 0),
    -- Pas de plafond sur used_count : un paiement tardif reprend son utilisation même si le plafond est atteint.
    CONSTRAINT ck_promo_codes_used_count CHECK (used_count >= 0)
);

COMMENT ON TABLE orders.promo_codes IS
    'Codes promo d''une boutique ; montants en unités mineures de la devise de la boutique';
COMMENT ON COLUMN orders.promo_codes.code IS 'Code saisi par le client, normalisé en majuscules';
COMMENT ON COLUMN orders.promo_codes.kind IS 'PERCENT : pourcentage du sous-total ; FIXED : montant fixe';
COMMENT ON COLUMN orders.promo_codes.max_discount_amount IS 'Plafond de la remise d''un code PERCENT ; NULL : sans plafond';
COMMENT ON COLUMN orders.promo_codes.currency IS
    'Devise de la boutique, recopiée par le serveur à la création, jamais lue dans la demande';
COMMENT ON COLUMN orders.promo_codes.min_order_amount IS 'Sous-total minimum du panier, avant remise ; 0 : aucun minimum';
COMMENT ON COLUMN orders.promo_codes.max_uses IS 'Nombre total d''utilisations ; NULL : sans plafond';
COMMENT ON COLUMN orders.promo_codes.max_uses_per_customer IS
    'Utilisations par numéro de téléphone du client ; NULL : sans plafond';
COMMENT ON COLUMN orders.promo_codes.used_count IS
    'Utilisations en cours : prise à la commande, rendue à son annulation (le remboursement ne la rend pas)';

CREATE TRIGGER trg_promo_codes_updated_at
    BEFORE UPDATE ON orders.promo_codes
    FOR EACH ROW EXECUTE FUNCTION orders.set_updated_at();

CREATE TABLE orders.promo_code_redemptions (
    shop_id         uuid        NOT NULL,
    order_id        uuid        NOT NULL,
    promo_code_id   uuid        NOT NULL,
    customer_phone  text        NOT NULL,
    discount_amount bigint      NOT NULL,
    redeemed_at     timestamptz NOT NULL DEFAULT now(),
    released_at     timestamptz,
    CONSTRAINT pk_promo_code_redemptions PRIMARY KEY (shop_id, order_id),
    CONSTRAINT fk_promo_code_redemptions_orders FOREIGN KEY (shop_id, order_id)
        REFERENCES orders.orders (shop_id, id) ON DELETE CASCADE,
    CONSTRAINT fk_promo_code_redemptions_promo_codes FOREIGN KEY (shop_id, promo_code_id)
        REFERENCES orders.promo_codes (shop_id, id),
    CONSTRAINT ck_promo_code_redemptions_phone CHECK (customer_phone ~ '^\+[1-9][0-9]{7,14}$'),
    CONSTRAINT ck_promo_code_redemptions_discount CHECK (discount_amount >= 0)
);

COMMENT ON TABLE orders.promo_code_redemptions IS
    'Une ligne par commande qui a utilisé un code promo ; released_at renseigné quand l''utilisation a été rendue';
COMMENT ON COLUMN orders.promo_code_redemptions.released_at IS
    'Commande annulée ou expirée : l''utilisation est rendue au code ; NULL tant qu''elle compte';

-- Utilisations qui comptent encore, par client : contrôle du plafond par client.
CREATE INDEX ix_promo_code_redemptions_active_by_customer
    ON orders.promo_code_redemptions (shop_id, promo_code_id, customer_phone)
    WHERE released_at IS NULL;

-- Remise de la commande. L'ancien code, qui n'écrit pas ces colonnes, reste valable : remise nulle par défaut.
ALTER TABLE orders.orders
    ADD COLUMN discount_amount bigint NOT NULL DEFAULT 0,
    ADD COLUMN promo_code      text;

COMMENT ON COLUMN orders.orders.discount_amount IS
    'Remise du code promo, déduite du sous-total ; la livraison n''est jamais remisée';
COMMENT ON COLUMN orders.orders.promo_code IS 'Code promo utilisé, tel qu''il était à la commande ; NULL sans code';

ALTER TABLE orders.orders DROP CONSTRAINT ck_orders_amounts;
ALTER TABLE orders.orders ADD CONSTRAINT ck_orders_amounts CHECK (
    subtotal_amount >= 0 AND delivery_amount >= 0
    AND discount_amount BETWEEN 0 AND subtotal_amount
    AND total_amount = subtotal_amount - discount_amount + delivery_amount);

ALTER TABLE orders.promo_codes ENABLE ROW LEVEL SECURITY;
ALTER TABLE orders.promo_codes FORCE ROW LEVEL SECURITY;
CREATE POLICY pol_promo_codes_isolation ON orders.promo_codes
    USING (shop_id = orders.current_shop_id()) WITH CHECK (shop_id = orders.current_shop_id());

ALTER TABLE orders.promo_code_redemptions ENABLE ROW LEVEL SECURITY;
ALTER TABLE orders.promo_code_redemptions FORCE ROW LEVEL SECURITY;
CREATE POLICY pol_promo_code_redemptions_isolation ON orders.promo_code_redemptions
    USING (shop_id = orders.current_shop_id()) WITH CHECK (shop_id = orders.current_shop_id());
