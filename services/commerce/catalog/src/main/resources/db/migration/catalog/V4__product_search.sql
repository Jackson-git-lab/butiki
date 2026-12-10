-- Recherche de la vitrine : plein texte (mots entiers ou début de mot) et trigrammes (fautes de frappe),
-- insensible aux accents et à la casse. « robe wax » trouve « Robe en Wax » ; « attieke » trouve « Attiéké ».
-- unaccent et pg_trgm sont des extensions « trusted » : le propriétaire de la base peut les créer.

CREATE EXTENSION IF NOT EXISTS unaccent WITH SCHEMA public;
CREATE EXTENSION IF NOT EXISTS pg_trgm WITH SCHEMA public;

-- unaccent() n'est pas IMMUTABLE (son dictionnaire pourrait changer) : on fixe le dictionnaire pour pouvoir
-- s'en servir dans une colonne générée et un index.
CREATE FUNCTION catalog.search_text(text) RETURNS text
    LANGUAGE sql IMMUTABLE PARALLEL SAFE STRICT AS $$
SELECT lower(public.unaccent('public.unaccent'::regdictionary, $1))
$$;

-- Configuration « simple » : pas de racinisation propre à une langue, les boutiques écrivent en français comme
-- en anglais. Le nom compte plus que la description (poids A et B).
ALTER TABLE catalog.products
    ADD COLUMN search_vector tsvector GENERATED ALWAYS AS (
        setweight(to_tsvector('simple', catalog.search_text(coalesce(name, ''))), 'A')
            || setweight(to_tsvector('simple', catalog.search_text(coalesce(description, ''))), 'B')
    ) STORED;

CREATE INDEX ix_products_search_vector ON catalog.products USING gin (search_vector);
CREATE INDEX ix_products_name_trgm ON catalog.products USING gin (catalog.search_text(name) public.gin_trgm_ops);

COMMENT ON COLUMN catalog.products.search_vector IS 'Nom (poids A) et description (B), sans accents, pour la recherche';
