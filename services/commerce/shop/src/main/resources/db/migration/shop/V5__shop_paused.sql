-- Mise en pause d'une boutique dont l'abonnement n'est pas payé après la grâce. Orthogonale au statut : on ne touche
-- pas à ck_shops_status, la modération (SUSPENDED) et la publication restent ce qu'elles sont.
ALTER TABLE shop.shops ADD COLUMN paused_at timestamptz;

COMMENT ON COLUMN shop.shops.paused_at IS
    'Début de la pause pour impayé ; NULL : pas en pause. La vitrine, le panier et les commandes sont fermés, rien n''est supprimé';
