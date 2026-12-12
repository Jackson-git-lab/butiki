-- Code court du lien de suivi envoyé par message : seule son empreinte SHA-256 est gardée, comme pour le jeton.
-- Ajout compatible : la colonne reste facultative (les commandes déjà enregistrées n'ont pas de code).

ALTER TABLE orders.order_tracking
    ADD COLUMN code_hash char(64),
    ADD CONSTRAINT uq_order_tracking_code UNIQUE (code_hash),
    ADD CONSTRAINT ck_order_tracking_code_hash CHECK (code_hash ~ '^[0-9a-f]{64}$');

COMMENT ON COLUMN orders.order_tracking.code_hash IS
    'SHA-256 (hexadécimal) du code court envoyé par message ; le code se recalcule, il n''est jamais enregistré';
