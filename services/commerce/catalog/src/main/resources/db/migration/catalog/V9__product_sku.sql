-- Référence (SKU) d'un produit : clé de rattachement de l'import CSV, qui met ainsi à jour au lieu de dupliquer.
-- Colonne nullable : compatible avec la version précédente de l'application, et les produits existants n'en ont pas.
ALTER TABLE catalog.products
    ADD COLUMN sku text,
    ADD CONSTRAINT ck_products_sku_length CHECK (sku IS NULL OR char_length(sku) BETWEEN 1 AND 64);

-- Unique par boutique sans tenir compte de la casse, archivés compris : un SKU désigne toujours le même produit.
CREATE UNIQUE INDEX uq_products_shop_id_sku ON catalog.products (shop_id, lower(sku)) WHERE sku IS NOT NULL;

COMMENT ON COLUMN catalog.products.sku IS 'Référence choisie par le commerçant ; unique dans la boutique, sans distinction de casse';
