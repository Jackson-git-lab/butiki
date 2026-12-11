-- La devise d'une commande vient du pays de sa boutique : plus de franc CFA implicite.
-- Compatible avec la version précédente de l'application, qui renseigne toujours la devise.
ALTER TABLE orders.orders
    ALTER COLUMN currency DROP DEFAULT,
    ADD CONSTRAINT ck_orders_currency CHECK (currency IN ('XOF', 'XAF', 'GNF', 'GMD', 'SLE', 'UGX'));

COMMENT ON TABLE orders.orders IS 'Commandes ; montants en unités mineures de la devise (ISO 4217)';
