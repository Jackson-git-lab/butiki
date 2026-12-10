-- Identifiant de corrélation de la requête d'origine, repris dans l'enveloppe du message publié.
ALTER TABLE catalog.outbox_events ADD COLUMN correlation_id text;
