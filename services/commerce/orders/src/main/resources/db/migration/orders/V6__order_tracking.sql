-- Suivi d'une commande par lien : le client reçoit un jeton aléatoire, la base n'en garde que l'empreinte SHA-256.
-- Ajout compatible : les commandes déjà enregistrées n'ont simplement pas de ligne ici (pas de lien de suivi).
--
-- Table à part, sans Row-Level Security : le visiteur n'est connecté à aucune boutique, il faut retrouver la
-- commande par l'empreinte seule, avant de connaître sa boutique. La table ne contient aucune donnée de la commande ;
-- tout le reste se lit ensuite sous la boutique trouvée, donc sous la Row-Level Security.

CREATE TABLE orders.order_tracking (
    token_hash char(64)    NOT NULL,
    shop_id    uuid        NOT NULL,
    order_id   uuid        NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_order_tracking PRIMARY KEY (token_hash),
    CONSTRAINT uq_order_tracking_order UNIQUE (shop_id, order_id),
    CONSTRAINT ck_order_tracking_hash CHECK (token_hash ~ '^[0-9a-f]{64}$'),
    CONSTRAINT fk_order_tracking_orders FOREIGN KEY (shop_id, order_id)
        REFERENCES orders.orders (shop_id, id) ON DELETE CASCADE
);

COMMENT ON TABLE orders.order_tracking IS
    'Jetons de suivi des commandes, hors Row-Level Security : seule l''empreinte du jeton est stockée';
COMMENT ON COLUMN orders.order_tracking.token_hash IS
    'SHA-256 (hexadécimal) du jeton de suivi ; le jeton lui-même n''est jamais enregistré';
