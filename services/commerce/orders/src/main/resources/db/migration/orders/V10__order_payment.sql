-- Paiement en ligne de la commande et événements reçus de Paiements.

ALTER TABLE orders.orders ADD COLUMN payment_id uuid;

-- Toutes les versions en service écrivent désormais le montant à payer : il devient obligatoire.
ALTER TABLE orders.orders NO FORCE ROW LEVEL SECURITY;
UPDATE orders.orders SET payable_amount = total_amount WHERE payable_amount IS NULL;
ALTER TABLE orders.orders FORCE ROW LEVEL SECURITY;
ALTER TABLE orders.orders ALTER COLUMN payable_amount SET NOT NULL;

COMMENT ON COLUMN orders.orders.payment_id IS
    'Paiement en ligne traité : celui qui a payé la commande ou, sinon, le premier refusé';

CREATE TABLE orders.processed_events (
    consumer     text        NOT NULL,
    event_id     uuid        NOT NULL,
    processed_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_processed_events PRIMARY KEY (consumer, event_id)
);

CREATE INDEX ix_processed_events_processed_at ON orders.processed_events (processed_at);

COMMENT ON TABLE orders.processed_events IS
    'Événements déjà traités, par consommateur : livraison « au moins une fois », traitement une seule fois';
