-- Informations légales du vendeur et date de publication de la boutique.
-- Loi n° 2013-546 du 30 juillet 2013 sur les transactions électroniques, article 5 : tout vendeur en ligne donne
-- à ses clients un accès simple et permanent à son identité.

ALTER TABLE shop.shops
    ADD COLUMN legal        jsonb,
    ADD COLUMN published_at timestamptz,
    ADD CONSTRAINT ck_shops_legal_object CHECK (legal IS NULL OR jsonb_typeof(legal) = 'object'),
    -- Une boutique publiée a toujours ses informations légales.
    ADD CONSTRAINT ck_shops_published_has_legal CHECK (status <> 'PUBLISHED' OR legal IS NOT NULL);

COMMENT ON COLUMN shop.shops.legal IS
    'Identité du vendeur affichée dans les conditions de vente (nom, adresse, e-mail, téléphone, RCCM…) ; NULL tant que non saisie';
COMMENT ON COLUMN shop.shops.published_at IS 'Dernière publication ; NULL si jamais publiée';
