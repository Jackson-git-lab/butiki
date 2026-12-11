-- La devise d'un produit vient du pays de sa boutique : plus de franc CFA implicite.
-- Compatible avec la version précédente de l'application, qui renseigne toujours la devise.
ALTER TABLE catalog.products
    ALTER COLUMN currency DROP DEFAULT,
    ADD CONSTRAINT ck_products_currency CHECK (currency IN ('XOF', 'XAF', 'GNF', 'GMD', 'SLE', 'UGX'));

COMMENT ON TABLE catalog.products IS 'Produits ; montants en unités mineures de la devise (ISO 4217)';
