-- Photos des produits : références vers les médias (module media), dans l'ordre d'affichage.

ALTER TABLE catalog.products
    ADD COLUMN images jsonb NOT NULL DEFAULT '[]',
    ADD CONSTRAINT ck_products_images_array CHECK (jsonb_typeof(images) = 'array');

COMMENT ON COLUMN catalog.products.images IS 'Photos [{mediaId, url, srcset}], la première est la photo principale';
