-- Événements de Paiements : boîte d'envoi (relais vers RabbitMQ) et marques de dédoublonnage des événements reçus.

-- Mêmes colonnes que les tables outbox de Commerce : le relais commun les lit toutes.
CREATE TABLE payments.outbox_events (
    shop_id        uuid        NOT NULL,
    id             uuid        NOT NULL,
    type           text        NOT NULL,
    version        integer     NOT NULL,
    payload        jsonb       NOT NULL,
    correlation_id text,
    occurred_at    timestamptz NOT NULL DEFAULT now(),
    published_at   timestamptz,
    CONSTRAINT pk_outbox_events PRIMARY KEY (id)
);

CREATE INDEX ix_outbox_events_unpublished ON payments.outbox_events (occurred_at) WHERE published_at IS NULL;

COMMENT ON TABLE payments.outbox_events IS 'Événements des paiements en attente de publication (patron outbox)';

CREATE TABLE payments.processed_events (
    consumer     text        NOT NULL,
    event_id     uuid        NOT NULL,
    processed_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_processed_events PRIMARY KEY (consumer, event_id)
);

CREATE INDEX ix_processed_events_processed_at ON payments.processed_events (processed_at);

COMMENT ON TABLE payments.processed_events IS
    'Événements déjà traités, par consommateur : livraison « au moins une fois », traitement une seule fois';
COMMENT ON COLUMN payments.processed_events.consumer IS 'Nom de la file du consommateur';
COMMENT ON COLUMN payments.processed_events.event_id IS 'Identifiant de l''enveloppe de l''événement';
