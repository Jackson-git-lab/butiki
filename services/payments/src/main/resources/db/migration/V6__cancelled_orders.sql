-- Commandes annulées annoncées par Commerce : plus de lien de paiement ni de nouvel essai. Table à part, car
-- l'annulation peut arriver avant la demande de paiement.

CREATE TABLE payments.cancelled_orders (
    shop_id      uuid        NOT NULL,
    order_id     uuid        NOT NULL,
    cancelled_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_cancelled_orders PRIMARY KEY (shop_id, order_id)
);

COMMENT ON TABLE payments.cancelled_orders IS 'Commandes annulées : elles ne peuvent plus être payées';
