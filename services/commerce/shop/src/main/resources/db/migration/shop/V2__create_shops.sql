-- Boutiques, protégées par Row-Level Security, et annuaire public de leurs adresses.
-- Conventions : docs/donnees.md

-- Boutique courante de la transaction, posée par l'application : set_config('app.shop_id', …, true).
-- NULL si rien n'est posé : les politiques ne laissent alors passer aucune ligne.
CREATE FUNCTION shop.current_shop_id() RETURNS uuid
    LANGUAGE sql STABLE AS $$
SELECT nullif(current_setting('app.shop_id', true), '')::uuid
$$;

COMMENT ON FUNCTION shop.current_shop_id() IS
    'Boutique courante (app.shop_id) lue par les politiques Row-Level Security ; NULL si absente';

CREATE TABLE shop.shops (
    id               uuid        NOT NULL,
    slug             text        NOT NULL,
    name             text        NOT NULL,
    category         text        NOT NULL,
    template         text        NOT NULL,
    theme            jsonb       NOT NULL DEFAULT '{}',
    status           text        NOT NULL DEFAULT 'DRAFT',
    owner_account_id uuid        NOT NULL,
    version          bigint      NOT NULL DEFAULT 0,
    created_at       timestamptz NOT NULL DEFAULT now(),
    updated_at       timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_shops PRIMARY KEY (id),
    CONSTRAINT uq_shops_slug UNIQUE (slug),
    -- Cible de la clé étrangère de l'annuaire, qui recopie le couple (id, slug).
    CONSTRAINT uq_shops_id_slug UNIQUE (id, slug),
    CONSTRAINT ck_shops_slug_format CHECK (slug ~ '^[a-z0-9][a-z0-9-]{1,38}[a-z0-9]$' AND slug !~ '--'),
    CONSTRAINT ck_shops_name_length CHECK (char_length(btrim(name)) BETWEEN 2 AND 60),
    CONSTRAINT ck_shops_category CHECK (category IN ('FASHION_BEAUTY', 'FOOD', 'CRAFTS', 'ELECTRONICS', 'HOME', 'OTHER')),
    CONSTRAINT ck_shops_template CHECK (template IN ('FASHION', 'GROCERY', 'GENERAL')),
    CONSTRAINT ck_shops_status CHECK (status IN ('DRAFT', 'PUBLISHED', 'SUSPENDED', 'CLOSED')),
    CONSTRAINT ck_shops_theme_object CHECK (jsonb_typeof(theme) = 'object')
);

COMMENT ON TABLE shop.shops IS
    'Boutiques. id joue le rôle de shop_id : une boutique ne voit que sa propre ligne';
COMMENT ON COLUMN shop.shops.slug IS 'Adresse de la vitrine : <slug>.butiki.ci';
COMMENT ON COLUMN shop.shops.theme IS 'Apparence choisie par le commerçant (couleur principale, logo)';
COMMENT ON COLUMN shop.shops.owner_account_id IS 'Compte propriétaire (service Identité), sans clé étrangère entre bases';

CREATE TRIGGER trg_shops_updated_at
    BEFORE UPDATE ON shop.shops
    FOR EACH ROW EXECUTE FUNCTION shop.set_updated_at();

-- FORCE : la politique s'applique aussi au propriétaire de la table, l'utilisateur de l'application.
ALTER TABLE shop.shops ENABLE ROW LEVEL SECURITY;
ALTER TABLE shop.shops FORCE ROW LEVEL SECURITY;

CREATE POLICY pol_shops_isolation ON shop.shops
    USING (id = shop.current_shop_id())
    WITH CHECK (id = shop.current_shop_id());

-- L'annuaire n'appartient à aucune boutique : il sert avant d'en connaître une (adresse libre ? quelle boutique
-- derrière cette adresse ?). Il ne contient rien de privé.
CREATE TABLE shop.shop_slugs (
    slug       text        NOT NULL,
    shop_id    uuid        NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_shop_slugs PRIMARY KEY (slug),
    CONSTRAINT uq_shop_slugs_shop_id UNIQUE (shop_id),
    -- Toujours d'accord avec la boutique : un changement d'adresse est recopié, une suppression aussi.
    CONSTRAINT fk_shop_slugs_shops FOREIGN KEY (shop_id, slug)
        REFERENCES shop.shops (id, slug) ON UPDATE CASCADE ON DELETE CASCADE
);

COMMENT ON TABLE shop.shop_slugs IS
    'Annuaire public adresse -> boutique, sans Row-Level Security : ne rien y ajouter de privé';
