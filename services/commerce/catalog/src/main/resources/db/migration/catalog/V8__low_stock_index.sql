-- Alerte « stock bas » de l'accueil du back-office : les produits en vente les moins fournis d'une boutique.
-- Index partiel (les brouillons et les archives n'y sont pas) ; ajout compatible avec la version précédente.
CREATE INDEX ix_products_shop_id_stock_on_sale
    ON catalog.products (shop_id, stock_quantity)
    WHERE status = 'ACTIVE';
