-- Ce qu'il faut pour écrire les messages de suivi : les événements de statut ne portent ni le numéro de commande
-- (annulation) ni la boutique. Ajout compatible : colonnes facultatives, repris de commerce.order.created.

ALTER TABLE notifications.order_contacts
    ADD COLUMN order_number    text,
    ADD COLUMN shop_name       text,
    ADD COLUMN shop_slug       text,
    ADD COLUMN delivery_method text;

COMMENT ON COLUMN notifications.order_contacts.locale IS 'Langue des messages : celle du pays de la boutique (fr ou en)';
COMMENT ON COLUMN notifications.order_contacts.order_number IS 'Numéro de la commande dans la boutique';
COMMENT ON COLUMN notifications.order_contacts.shop_name IS 'Nom de la boutique';
COMMENT ON COLUMN notifications.order_contacts.shop_slug IS 'Adresse de la boutique, pour le lien de suivi';
COMMENT ON COLUMN notifications.order_contacts.delivery_method IS 'HOME ou PICKUP';
