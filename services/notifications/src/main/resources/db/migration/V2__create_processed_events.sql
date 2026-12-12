-- Marque de dédoublonnage : un événement (identifiant de l'enveloppe) n'est traité qu'une fois par consommateur.
-- Écrite dans la transaction des effets ; purgée après 30 jours (RetentionJob).

CREATE TABLE notifications.processed_events (
    consumer     text        NOT NULL,
    event_id     uuid        NOT NULL,
    processed_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_processed_events PRIMARY KEY (consumer, event_id)
);

CREATE INDEX ix_processed_events_processed_at ON notifications.processed_events (processed_at);

COMMENT ON TABLE notifications.processed_events IS
    'Événements déjà traités, par consommateur : livraison « au moins une fois », traitement une seule fois';
COMMENT ON COLUMN notifications.processed_events.consumer IS 'Nom de la file du consommateur';
COMMENT ON COLUMN notifications.processed_events.event_id IS 'Identifiant de l''enveloppe de l''événement (UUID v7)';
COMMENT ON COLUMN notifications.processed_events.processed_at IS 'Date du traitement ; sert à la purge';
