-- Nom du point de retrait choisi, pour le message « prête au retrait ». Colonne facultative.

ALTER TABLE notifications.order_contacts ADD COLUMN pickup_name text;

COMMENT ON COLUMN notifications.order_contacts.pickup_name IS
    'Point de retrait de la commande ; NULL à domicile ou pour un retrait à la boutique';
