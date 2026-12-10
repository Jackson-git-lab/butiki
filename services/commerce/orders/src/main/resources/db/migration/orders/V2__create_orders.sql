-- Commandes : la commande, ses lignes, l'historique de ses statuts, et la table outbox des événements.
-- Conventions : docs/donnees.md ; isolation par boutique : Row-Level Security sur chaque table de boutique.

CREATE FUNCTION orders.current_shop_id() RETURNS uuid
    LANGUAGE sql STABLE AS $$
SELECT nullif(current_setting('app.shop_id', true), '')::uuid
$$;

COMMENT ON FUNCTION orders.current_shop_id() IS
    'Boutique courante (app.shop_id) lue par les politiques Row-Level Security ; NULL si absente';

CREATE TABLE orders.orders (
    shop_id             uuid        NOT NULL,
    id                  uuid        NOT NULL,
    number              text        NOT NULL,
    status              text        NOT NULL,
    payment_method      text        NOT NULL,
    customer_account_id uuid,
    customer_phone      text        NOT NULL,
    customer_name       text,
    subtotal_amount     bigint      NOT NULL,
    delivery_amount     bigint      NOT NULL DEFAULT 0,
    total_amount        bigint      NOT NULL,
    currency            char(3)     NOT NULL DEFAULT 'XOF',
    version             bigint      NOT NULL DEFAULT 0,
    created_at          timestamptz NOT NULL DEFAULT now(),
    updated_at          timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_orders PRIMARY KEY (shop_id, id),
    CONSTRAINT uq_orders_shop_id_number UNIQUE (shop_id, number),
    CONSTRAINT ck_orders_status CHECK (status IN
        ('PENDING_PAYMENT', 'PAID', 'PREPARING', 'SHIPPED', 'DELIVERED', 'CANCELLED', 'REFUNDED')),
    CONSTRAINT ck_orders_payment_method CHECK (payment_method IN ('WAVE', 'CARD', 'CASH_ON_DELIVERY')),
    CONSTRAINT ck_orders_customer_phone CHECK (customer_phone ~ '^\+[1-9][0-9]{7,14}$'),
    CONSTRAINT ck_orders_amounts CHECK (subtotal_amount >= 0 AND delivery_amount >= 0
        AND total_amount = subtotal_amount + delivery_amount)
);

COMMENT ON TABLE orders.orders IS 'Commandes ; montants en unités entières de la devise (FCFA sans centimes)';
COMMENT ON COLUMN orders.orders.number IS 'Numéro lisible, unique dans la boutique, donné au client';
COMMENT ON COLUMN orders.orders.customer_account_id IS 'Compte Identité du client ; NULL pour une commande en invité';

CREATE INDEX ix_orders_shop_id_created_at ON orders.orders (shop_id, created_at DESC);
CREATE INDEX ix_orders_shop_id_status ON orders.orders (shop_id, status);

CREATE TABLE orders.order_lines (
    shop_id           uuid    NOT NULL,
    order_id          uuid    NOT NULL,
    position          integer NOT NULL,
    product_id        uuid    NOT NULL,
    variant_id        uuid,
    product_name      text    NOT NULL,
    variant_label     text,
    quantity          integer NOT NULL,
    unit_price_amount bigint  NOT NULL,
    CONSTRAINT pk_order_lines PRIMARY KEY (shop_id, order_id, position),
    CONSTRAINT fk_order_lines_orders FOREIGN KEY (shop_id, order_id)
        REFERENCES orders.orders (shop_id, id) ON DELETE CASCADE,
    CONSTRAINT ck_order_lines_quantity_positive CHECK (quantity > 0),
    CONSTRAINT ck_order_lines_price_positive CHECK (unit_price_amount >= 0)
);

COMMENT ON TABLE orders.order_lines IS
    'Lignes de commande : nom et prix copiés au moment de l''achat, le catalogue peut changer ensuite';

-- Historique en ajout seul : une ligne par changement de statut, jamais modifiée.
CREATE TABLE orders.order_status_changes (
    shop_id     uuid        NOT NULL,
    order_id    uuid        NOT NULL,
    position    integer     NOT NULL,
    from_status text,
    to_status   text        NOT NULL,
    reason      text,
    actor       text        NOT NULL,
    changed_at  timestamptz NOT NULL,
    CONSTRAINT pk_order_status_changes PRIMARY KEY (shop_id, order_id, position),
    CONSTRAINT fk_order_status_changes_orders FOREIGN KEY (shop_id, order_id)
        REFERENCES orders.orders (shop_id, id) ON DELETE CASCADE,
    CONSTRAINT ck_order_status_changes_actor CHECK (actor IN ('CUSTOMER', 'MERCHANT', 'SYSTEM'))
);

COMMENT ON TABLE orders.order_status_changes IS 'Historique des statuts d''une commande (première ligne : création)';

-- Mêmes colonnes que catalog.outbox_events : un seul relais les lit toutes.
CREATE TABLE orders.outbox_events (
    shop_id        uuid        NOT NULL,
    id             uuid        NOT NULL,
    type           text        NOT NULL,
    version        integer     NOT NULL,
    payload        jsonb       NOT NULL,
    correlation_id text,
    occurred_at    timestamptz NOT NULL DEFAULT now(),
    published_at   timestamptz,
    CONSTRAINT pk_outbox_events PRIMARY KEY (id)
);

COMMENT ON TABLE orders.outbox_events IS 'Événements des commandes en attente de publication (patron outbox)';

CREATE INDEX ix_outbox_events_unpublished ON orders.outbox_events (occurred_at) WHERE published_at IS NULL;

CREATE TRIGGER trg_orders_updated_at
    BEFORE UPDATE ON orders.orders
    FOR EACH ROW EXECUTE FUNCTION orders.set_updated_at();

ALTER TABLE orders.orders ENABLE ROW LEVEL SECURITY;
ALTER TABLE orders.orders FORCE ROW LEVEL SECURITY;
CREATE POLICY pol_orders_isolation ON orders.orders
    USING (shop_id = orders.current_shop_id()) WITH CHECK (shop_id = orders.current_shop_id());

ALTER TABLE orders.order_lines ENABLE ROW LEVEL SECURITY;
ALTER TABLE orders.order_lines FORCE ROW LEVEL SECURITY;
CREATE POLICY pol_order_lines_isolation ON orders.order_lines
    USING (shop_id = orders.current_shop_id()) WITH CHECK (shop_id = orders.current_shop_id());

ALTER TABLE orders.order_status_changes ENABLE ROW LEVEL SECURITY;
ALTER TABLE orders.order_status_changes FORCE ROW LEVEL SECURITY;
CREATE POLICY pol_order_status_changes_isolation ON orders.order_status_changes
    USING (shop_id = orders.current_shop_id()) WITH CHECK (shop_id = orders.current_shop_id());
