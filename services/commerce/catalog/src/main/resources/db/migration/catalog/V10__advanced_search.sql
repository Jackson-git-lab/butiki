-- Recherche avancée : tris par prix et filtres sur les produits en vente, filtre par option de variante.
-- Le plein texte (search_vector) et les trigrammes (nom) viennent de V4 ; il ne manque que des index d'appui.

-- Tri et filtre par prix, et pagination par curseur sur (prix, id), parmi les produits en vente seulement.
CREATE INDEX ix_products_on_sale_price ON catalog.products (shop_id, price_amount, id) WHERE status = 'ACTIVE';

-- Nouveautés : curseur sur (date de création, id), parmi les produits en vente.
CREATE INDEX ix_products_on_sale_created_at ON catalog.products (shop_id, created_at DESC, id DESC)
    WHERE status = 'ACTIVE';

-- Filtre « Taille = M » : recherche d'une clé et d'une valeur dans les options d'une variante.
CREATE INDEX ix_product_variants_options ON catalog.product_variants USING gin (options jsonb_path_ops);
