-- Liaison avec Paiements : événements à publier, événements déjà traités, ouverture du renouvellement à J-5.
-- Décisions : ADR 0023 (points 1, 4 et 5).

-- Mêmes colonnes que orders.outbox_events : un seul relais les lit toutes (donc sans Row-Level Security).
CREATE TABLE subscriptions.outbox_events (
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

COMMENT ON TABLE subscriptions.outbox_events IS 'Événements des abonnements en attente de publication (patron outbox)';

CREATE INDEX ix_outbox_events_unpublished ON subscriptions.outbox_events (occurred_at) WHERE published_at IS NULL;

CREATE TABLE subscriptions.processed_events (
    consumer     text        NOT NULL,
    event_id     uuid        NOT NULL,
    processed_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_processed_events PRIMARY KEY (consumer, event_id)
);

CREATE INDEX ix_processed_events_processed_at ON subscriptions.processed_events (processed_at);

COMMENT ON TABLE subscriptions.processed_events IS
    'Événements déjà traités par chaque file : un événement livré deux fois n''a d''effet qu''une fois';

-- Les abonnements actifs ont maintenant un pas intermédiaire : l'ouverture de l'échéance suivante, 5 jours avant la fin
-- de la période (valeur par défaut de butiki.subscriptions.renewal-lead-days). L'intervalle de 5 jours est fixe ici,
-- alors que renewal-lead-days est réglable : les lignes déjà présentes gardent ces 5 jours.
UPDATE subscriptions.subscriptions
SET next_action_at = current_period_end - interval '5 days'
WHERE status = 'ACTIVE' AND next_action_at = current_period_end;
