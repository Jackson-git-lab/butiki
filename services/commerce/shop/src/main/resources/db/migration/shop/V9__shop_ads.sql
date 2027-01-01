-- Publicités de la boutique : bannières, emplacements, messages du bandeau et vente flash.
-- Conventions : docs/donnees.md

CREATE TABLE shop.shop_ads (
    shop_id      uuid        NOT NULL,
    id           uuid        NOT NULL,
    kind         text        NOT NULL,
    position     integer     NOT NULL,
    media_id     uuid        NOT NULL,
    image_url    text        NOT NULL,
    image_srcset text        NOT NULL,
    title        text        NOT NULL,
    body         text,
    cta          text,
    tone         text        NOT NULL,
    terms        text,
    target_type  text        NOT NULL,
    target_id    uuid,
    active       boolean     NOT NULL DEFAULT true,
    ends_on      date,
    version      bigint      NOT NULL DEFAULT 0,
    created_at   timestamptz NOT NULL DEFAULT now(),
    updated_at   timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_shop_ads PRIMARY KEY (shop_id, id),
    CONSTRAINT fk_shop_ads_shops FOREIGN KEY (shop_id) REFERENCES shop.shops (id) ON DELETE CASCADE,
    CONSTRAINT ck_shop_ads_kind CHECK (kind IN ('SLIDE', 'TILE')),
    CONSTRAINT ck_shop_ads_title CHECK (char_length(title) BETWEEN 1 AND 50),
    CONSTRAINT ck_shop_ads_body CHECK (char_length(body) <= 90),
    CONSTRAINT ck_shop_ads_cta CHECK (char_length(cta) <= 24),
    CONSTRAINT ck_shop_ads_terms CHECK (char_length(terms) <= 140),
    CONSTRAINT ck_shop_ads_tone CHECK (tone IN ('DARK', 'LIGHT')),
    CONSTRAINT ck_shop_ads_target_type CHECK (target_type IN ('COLLECTION', 'SALES', 'CATEGORY', 'PRODUCT')),
    CONSTRAINT ck_shop_ads_target_id CHECK ((target_type IN ('CATEGORY', 'PRODUCT')) = (target_id IS NOT NULL))
);

COMMENT ON TABLE shop.shop_ads IS 'Bannières (SLIDE) et emplacements (TILE) de l''accueil d''une boutique';
COMMENT ON COLUMN shop.shop_ads.media_id IS 'Image parmi les médias de la boutique ; adresses recopiées à l''enregistrement';
COMMENT ON COLUMN shop.shop_ads.target_id IS 'Catégorie ou produit du catalogue, sans clé étrangère entre modules';
COMMENT ON COLUMN shop.shop_ads.ends_on IS 'Dernier jour de diffusion, dans le fuseau du pays de la boutique';

CREATE INDEX ix_shop_ads_order ON shop.shop_ads (shop_id, kind, position);

CREATE TRIGGER trg_shop_ads_updated_at
    BEFORE UPDATE ON shop.shop_ads
    FOR EACH ROW EXECUTE FUNCTION shop.set_updated_at();

ALTER TABLE shop.shop_ads ENABLE ROW LEVEL SECURITY;
ALTER TABLE shop.shop_ads FORCE ROW LEVEL SECURITY;

CREATE POLICY pol_shop_ads_isolation ON shop.shop_ads
    USING (shop_id = shop.current_shop_id())
    WITH CHECK (shop_id = shop.current_shop_id());

CREATE TABLE shop.shop_ad_settings (
    shop_id            uuid        NOT NULL,
    ticker             text[]      NOT NULL DEFAULT '{}',
    flash_sale_ends_at timestamptz,
    updated_at         timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_shop_ad_settings PRIMARY KEY (shop_id),
    CONSTRAINT fk_shop_ad_settings_shops FOREIGN KEY (shop_id) REFERENCES shop.shops (id) ON DELETE CASCADE,
    CONSTRAINT ck_shop_ad_settings_ticker CHECK (cardinality(ticker) <= 5)
);

COMMENT ON TABLE shop.shop_ad_settings IS 'Messages du bandeau et fin de la vente flash d''une boutique';

CREATE TRIGGER trg_shop_ad_settings_updated_at
    BEFORE UPDATE ON shop.shop_ad_settings
    FOR EACH ROW EXECUTE FUNCTION shop.set_updated_at();

ALTER TABLE shop.shop_ad_settings ENABLE ROW LEVEL SECURITY;
ALTER TABLE shop.shop_ad_settings FORCE ROW LEVEL SECURITY;

CREATE POLICY pol_shop_ad_settings_isolation ON shop.shop_ad_settings
    USING (shop_id = shop.current_shop_id())
    WITH CHECK (shop_id = shop.current_shop_id());
