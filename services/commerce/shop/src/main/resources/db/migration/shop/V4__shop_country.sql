-- Pays de la boutique, fixé à la création. Ajout compatible : les boutiques existantes sont en Côte d'Ivoire.
-- Liste : contracts/countries.json.

ALTER TABLE shop.shops
    ADD COLUMN country char(2) NOT NULL DEFAULT 'CI',
    ADD CONSTRAINT ck_shops_country CHECK (country IN ('CI', 'SN', 'ML', 'BF', 'NE', 'CM', 'GN', 'GM', 'SL', 'UG'));

COMMENT ON COLUMN shop.shops.country IS 'Pays (ISO 3166-1 alpha-2) : donne la devise et la langue de la vitrine ; ne change plus';
