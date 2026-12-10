-- Catalogue : catégories, produits, variantes, et la table outbox des événements du catalogue.
-- Conventions : docs/donnees.md ; isolation par boutique : Row-Level Security sur chaque table.

CREATE FUNCTION catalog.current_shop_id() RETURNS uuid
    LANGUAGE sql STABLE AS $$
SELECT nullif(current_setting('app.shop_id', true), '')::uuid
$$;

COMMENT ON FUNCTION catalog.current_shop_id() IS
    'Boutique courante (app.shop_id) lue par les politiques Row-Level Security ; NULL si absente';

CREATE TABLE catalog.categories (
    shop_id    uuid        NOT NULL,
    id         uuid        NOT NULL,
    name       text        NOT NULL,
    position   integer     NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_categories PRIMARY KEY (shop_id, id),
    CONSTRAINT uq_categories_shop_id_name UNIQUE (shop_id, name),
    CONSTRAINT ck_categories_name_length CHECK (char_length(btrim(name)) BETWEEN 1 AND 60)
);

COMMENT ON TABLE catalog.categories IS 'Catégories (collections) de produits d''une boutique';

CREATE TABLE catalog.products (
    shop_id             uuid        NOT NULL,
    id                  uuid        NOT NULL,
    name                text        NOT NULL,
    description         text,
    price_amount        bigint      NOT NULL,
    compare_at_amount   bigint,
    currency            char(3)     NOT NULL DEFAULT 'XOF',
    status              text        NOT NULL DEFAULT 'DRAFT',
    category_id         uuid,
    attributes          jsonb       NOT NULL DEFAULT '{}',
    stock_quantity      integer     NOT NULL DEFAULT 0,
    low_stock_threshold integer     NOT NULL DEFAULT 0,
    version             bigint      NOT NULL DEFAULT 0,
    created_at          timestamptz NOT NULL DEFAULT now(),
    updated_at          timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_products PRIMARY KEY (shop_id, id),
    -- Seule la catégorie est remise à NULL quand elle disparaît, pas shop_id (PostgreSQL 15+).
    CONSTRAINT fk_products_categories FOREIGN KEY (shop_id, category_id)
        REFERENCES catalog.categories (shop_id, id) ON DELETE SET NULL (category_id),
    CONSTRAINT ck_products_name_length CHECK (char_length(btrim(name)) BETWEEN 2 AND 120),
    CONSTRAINT ck_products_price_positive CHECK (price_amount > 0),
    CONSTRAINT ck_products_compare_at_above_price CHECK (compare_at_amount IS NULL OR compare_at_amount > price_amount),
    CONSTRAINT ck_products_status CHECK (status IN ('DRAFT', 'ACTIVE', 'ARCHIVED')),
    CONSTRAINT ck_products_stock_positive CHECK (stock_quantity >= 0 AND low_stock_threshold >= 0),
    CONSTRAINT ck_products_attributes_object CHECK (jsonb_typeof(attributes) = 'object')
);

COMMENT ON TABLE catalog.products IS 'Produits ; montants en unités entières de la devise (FCFA sans centimes)';
COMMENT ON COLUMN catalog.products.compare_at_amount IS 'Prix barré, toujours supérieur au prix';
COMMENT ON COLUMN catalog.products.attributes IS 'Caractéristiques libres (matière, origine…), jamais filtrées en SQL';
COMMENT ON COLUMN catalog.products.stock_quantity IS 'Stock du produit sans variantes ; avec variantes, somme de leurs stocks';

CREATE INDEX ix_products_shop_id_created_at ON catalog.products (shop_id, created_at DESC);
CREATE INDEX ix_products_shop_id_status ON catalog.products (shop_id, status);
CREATE INDEX ix_products_shop_id_category_id ON catalog.products (shop_id, category_id);

CREATE TABLE catalog.product_variants (
    shop_id        uuid    NOT NULL,
    product_id     uuid    NOT NULL,
    id             uuid    NOT NULL,
    position       integer NOT NULL,
    options        jsonb   NOT NULL,
    sku            text,
    price_amount   bigint,
    stock_quantity integer NOT NULL DEFAULT 0,
    CONSTRAINT pk_product_variants PRIMARY KEY (shop_id, product_id, position),
    CONSTRAINT uq_product_variants_shop_id_id UNIQUE (shop_id, id),
    CONSTRAINT fk_product_variants_products FOREIGN KEY (shop_id, product_id)
        REFERENCES catalog.products (shop_id, id) ON DELETE CASCADE,
    CONSTRAINT ck_product_variants_price_positive CHECK (price_amount IS NULL OR price_amount > 0),
    CONSTRAINT ck_product_variants_stock_positive CHECK (stock_quantity >= 0),
    CONSTRAINT ck_product_variants_options_object CHECK (jsonb_typeof(options) = 'object')
);

COMMENT ON TABLE catalog.product_variants IS 'Déclinaisons d''un produit (taille, couleur…), chacune avec son stock';
COMMENT ON COLUMN catalog.product_variants.price_amount IS 'Prix propre à la variante ; NULL : prix du produit';

-- Événements à publier, écrits dans la même transaction que le changement (outbox) ; un relais les envoie à
-- RabbitMQ puis remplit published_at. Sans Row-Level Security : le relais lit les événements de toutes les
-- boutiques. L'API n'y lit jamais rien.
CREATE TABLE catalog.outbox_events (
    shop_id      uuid        NOT NULL,
    id           uuid        NOT NULL,
    type         text        NOT NULL,
    version      integer     NOT NULL,
    payload      jsonb       NOT NULL,
    occurred_at  timestamptz NOT NULL DEFAULT now(),
    published_at timestamptz,
    CONSTRAINT pk_outbox_events PRIMARY KEY (id)
);

COMMENT ON TABLE catalog.outbox_events IS 'Événements du catalogue en attente de publication (patron outbox)';

CREATE INDEX ix_outbox_events_unpublished ON catalog.outbox_events (occurred_at) WHERE published_at IS NULL;

CREATE TRIGGER trg_categories_updated_at
    BEFORE UPDATE ON catalog.categories
    FOR EACH ROW EXECUTE FUNCTION catalog.set_updated_at();

CREATE TRIGGER trg_products_updated_at
    BEFORE UPDATE ON catalog.products
    FOR EACH ROW EXECUTE FUNCTION catalog.set_updated_at();

ALTER TABLE catalog.categories ENABLE ROW LEVEL SECURITY;
ALTER TABLE catalog.categories FORCE ROW LEVEL SECURITY;
CREATE POLICY pol_categories_isolation ON catalog.categories
    USING (shop_id = catalog.current_shop_id()) WITH CHECK (shop_id = catalog.current_shop_id());

ALTER TABLE catalog.products ENABLE ROW LEVEL SECURITY;
ALTER TABLE catalog.products FORCE ROW LEVEL SECURITY;
CREATE POLICY pol_products_isolation ON catalog.products
    USING (shop_id = catalog.current_shop_id()) WITH CHECK (shop_id = catalog.current_shop_id());

ALTER TABLE catalog.product_variants ENABLE ROW LEVEL SECURITY;
ALTER TABLE catalog.product_variants FORCE ROW LEVEL SECURITY;
CREATE POLICY pol_product_variants_isolation ON catalog.product_variants
    USING (shop_id = catalog.current_shop_id()) WITH CHECK (shop_id = catalog.current_shop_id());
