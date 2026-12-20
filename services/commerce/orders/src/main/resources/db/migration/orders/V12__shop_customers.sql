-- Clients d'une boutique : fiche créée à la commande, adresses réutilisables, lien facultatif avec un compte
-- Identité, et journal des effacements. Les commandes y sont rattachées par shop_customer_id.
-- Conventions : docs/donnees.md ; isolation par boutique : Row-Level Security sur chaque table de boutique.

CREATE TABLE orders.shop_customers (
    shop_id                   uuid        NOT NULL,
    id                        uuid        NOT NULL,
    name                      text,
    phone                     text,
    email                     text,
    sms_marketing_consent     boolean     NOT NULL DEFAULT false,
    sms_consent_changed_at    timestamptz,
    email_marketing_consent   boolean     NOT NULL DEFAULT false,
    email_consent_changed_at  timestamptz,
    orders_count              integer     NOT NULL DEFAULT 0,
    total_spent_amount        bigint      NOT NULL DEFAULT 0,
    currency                  char(3)     NOT NULL,
    last_order_at             timestamptz,
    erased_at                 timestamptz,
    version                   bigint      NOT NULL DEFAULT 0,
    created_at                timestamptz NOT NULL DEFAULT now(),
    updated_at                timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_shop_customers PRIMARY KEY (shop_id, id),
    CONSTRAINT ck_shop_customers_phone CHECK (phone IS NULL OR phone ~ '^\+[1-9][0-9]{7,14}$'),
    CONSTRAINT ck_shop_customers_email CHECK (email IS NULL OR (email = lower(email) AND email LIKE '%_@_%.__%')),
    CONSTRAINT ck_shop_customers_counters CHECK (orders_count >= 0 AND total_spent_amount >= 0),
    -- Un client effacé ne garde ni identité ni consentement : seuls restent son identifiant et ses compteurs.
    CONSTRAINT ck_shop_customers_erased CHECK (erased_at IS NULL OR (
        name IS NULL AND phone IS NULL AND email IS NULL
        AND NOT sms_marketing_consent AND NOT email_marketing_consent)),
    -- Un client actif se joint par au moins un moyen de contact.
    CONSTRAINT ck_shop_customers_contact CHECK (erased_at IS NOT NULL OR phone IS NOT NULL OR email IS NOT NULL)
);

COMMENT ON TABLE orders.shop_customers IS
    'Client d''une boutique, rapproché à la commande par téléphone puis e-mail ; montants en unités mineures';
COMMENT ON COLUMN orders.shop_customers.phone IS 'Format international (E.164) ; NULL une fois le client effacé';
COMMENT ON COLUMN orders.shop_customers.email IS 'En minuscules ; NULL tant que le client n''en a pas donné';
COMMENT ON COLUMN orders.shop_customers.sms_marketing_consent IS
    'Consentement explicite aux SMS promotionnels, donné par le client à la commande ; révocable à tout moment';
COMMENT ON COLUMN orders.shop_customers.orders_count IS 'Commandes ni annulées ni remboursées';
COMMENT ON COLUMN orders.shop_customers.total_spent_amount IS
    'Somme des totaux des commandes ni annulées ni remboursées, dans la devise de la boutique';
COMMENT ON COLUMN orders.shop_customers.erased_at IS
    'Effacement à la demande : l''identité est supprimée, les commandes restent pour la comptabilité';

-- Un client par téléphone et par e-mail dans une boutique : le rapprochement ne crée jamais de doublon.
CREATE UNIQUE INDEX uq_shop_customers_shop_id_phone ON orders.shop_customers (shop_id, phone) WHERE phone IS NOT NULL;
CREATE UNIQUE INDEX uq_shop_customers_shop_id_email ON orders.shop_customers (shop_id, email) WHERE email IS NOT NULL;
CREATE INDEX ix_shop_customers_shop_id_last_order_at ON orders.shop_customers (shop_id, last_order_at DESC, id DESC);

CREATE TRIGGER trg_shop_customers_updated_at
    BEFORE UPDATE ON orders.shop_customers
    FOR EACH ROW EXECUTE FUNCTION orders.set_updated_at();

CREATE TABLE orders.customer_addresses (
    shop_id           uuid        NOT NULL,
    id                uuid        NOT NULL,
    shop_customer_id  uuid        NOT NULL,
    area              text        NOT NULL,
    district          text        NOT NULL,
    landmark          text        NOT NULL DEFAULT '',
    use_count         integer     NOT NULL DEFAULT 1,
    last_used_at      timestamptz NOT NULL DEFAULT now(),
    created_at        timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_customer_addresses PRIMARY KEY (shop_id, id),
    CONSTRAINT fk_customer_addresses_shop_customers FOREIGN KEY (shop_id, shop_customer_id)
        REFERENCES orders.shop_customers (shop_id, id) ON DELETE CASCADE,
    CONSTRAINT uq_customer_addresses_place UNIQUE (shop_id, shop_customer_id, area, district, landmark),
    CONSTRAINT ck_customer_addresses_use_count CHECK (use_count > 0)
);

COMMENT ON TABLE orders.customer_addresses IS
    'Adresses de livraison à domicile déjà utilisées par un client, proposées à sa prochaine commande';
COMMENT ON COLUMN orders.customer_addresses.landmark IS 'Repère donné au livreur ; chaîne vide sans repère';

CREATE INDEX ix_customer_addresses_shop_id_customer_last_used
    ON orders.customer_addresses (shop_id, shop_customer_id, last_used_at DESC);

CREATE TABLE orders.customer_account_links (
    shop_id           uuid        NOT NULL,
    account_id        uuid        NOT NULL,
    shop_customer_id  uuid        NOT NULL,
    linked_at         timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_customer_account_links PRIMARY KEY (shop_id, account_id),
    CONSTRAINT fk_customer_account_links_shop_customers FOREIGN KEY (shop_id, shop_customer_id)
        REFERENCES orders.shop_customers (shop_id, id) ON DELETE CASCADE,
    CONSTRAINT uq_customer_account_links_shop_customer UNIQUE (shop_id, shop_customer_id)
);

COMMENT ON TABLE orders.customer_account_links IS
    'Compte Identité d''un client connecté à la commande ; pas de clé étrangère : Identité est un autre service';

CREATE TABLE orders.customer_erasures (
    shop_id               uuid        NOT NULL,
    id                    uuid        NOT NULL,
    shop_customer_id      uuid        NOT NULL,
    orders_kept           integer     NOT NULL,
    addresses_deleted     integer     NOT NULL,
    erased_at             timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_customer_erasures PRIMARY KEY (shop_id, id),
    CONSTRAINT uq_customer_erasures_shop_customer UNIQUE (shop_id, shop_customer_id),
    CONSTRAINT ck_customer_erasures_counts CHECK (orders_kept >= 0 AND addresses_deleted >= 0)
);

COMMENT ON TABLE orders.customer_erasures IS
    'Journal des effacements à la demande ; aucune donnée personnelle : ni nom, ni téléphone, ni e-mail';

-- Rattachement des commandes à leur client ; facultatif : les commandes déjà enregistrées n'en ont pas.
ALTER TABLE orders.orders
    ADD COLUMN shop_customer_id uuid,
    ADD CONSTRAINT fk_orders_shop_customers FOREIGN KEY (shop_id, shop_customer_id)
        REFERENCES orders.shop_customers (shop_id, id);

COMMENT ON COLUMN orders.orders.shop_customer_id IS
    'Client de la boutique, rapproché à la commande ; NULL pour une commande antérieure à la fiche client';

CREATE INDEX ix_orders_shop_id_shop_customer_id_created_at
    ON orders.orders (shop_id, shop_customer_id, created_at DESC) WHERE shop_customer_id IS NOT NULL;

ALTER TABLE orders.shop_customers ENABLE ROW LEVEL SECURITY;
ALTER TABLE orders.shop_customers FORCE ROW LEVEL SECURITY;
CREATE POLICY pol_shop_customers_isolation ON orders.shop_customers
    USING (shop_id = orders.current_shop_id()) WITH CHECK (shop_id = orders.current_shop_id());

ALTER TABLE orders.customer_addresses ENABLE ROW LEVEL SECURITY;
ALTER TABLE orders.customer_addresses FORCE ROW LEVEL SECURITY;
CREATE POLICY pol_customer_addresses_isolation ON orders.customer_addresses
    USING (shop_id = orders.current_shop_id()) WITH CHECK (shop_id = orders.current_shop_id());

ALTER TABLE orders.customer_account_links ENABLE ROW LEVEL SECURITY;
ALTER TABLE orders.customer_account_links FORCE ROW LEVEL SECURITY;
CREATE POLICY pol_customer_account_links_isolation ON orders.customer_account_links
    USING (shop_id = orders.current_shop_id()) WITH CHECK (shop_id = orders.current_shop_id());

ALTER TABLE orders.customer_erasures ENABLE ROW LEVEL SECURITY;
ALTER TABLE orders.customer_erasures FORCE ROW LEVEL SECURITY;
CREATE POLICY pol_customer_erasures_isolation ON orders.customer_erasures
    USING (shop_id = orders.current_shop_id()) WITH CHECK (shop_id = orders.current_shop_id());
