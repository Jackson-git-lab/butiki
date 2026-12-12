-- Frais du paiement en ligne : total_amount reste ce que reçoit le commerçant, payable_amount est ce que paie le
-- client. payable_amount reste facultative tant qu'une version sans ces colonnes peut écrire des commandes.

ALTER TABLE orders.orders
    ADD COLUMN payment_fee_amount  bigint  NOT NULL DEFAULT 0,
    ADD COLUMN payable_amount      bigint,
    ADD COLUMN collection_rate_bps integer,
    ADD COLUMN payout_rate_bps     integer,
    ADD COLUMN paid_late           boolean NOT NULL DEFAULT false,
    ADD CONSTRAINT ck_orders_payment_fee CHECK (payment_fee_amount >= 0
        AND (payable_amount IS NULL OR payable_amount = total_amount + payment_fee_amount));

-- Les commandes existantes n'ont pas de frais. La Row-Level Security est forcée même pour le propriétaire de la
-- table : elle est levée le temps de la mise à jour, dans la transaction de la migration.
ALTER TABLE orders.orders NO FORCE ROW LEVEL SECURITY;
UPDATE orders.orders SET payable_amount = total_amount;
ALTER TABLE orders.orders FORCE ROW LEVEL SECURITY;

COMMENT ON COLUMN orders.orders.payment_fee_amount IS 'Frais de paiement en ligne, payés par le client';
COMMENT ON COLUMN orders.orders.payable_amount IS 'Montant payé par le client : total_amount et frais';
COMMENT ON COLUMN orders.orders.collection_rate_bps IS
    'Taux d''encaissement appliqué, en points de base ; NULL sans paiement en ligne';
COMMENT ON COLUMN orders.orders.payout_rate_bps IS
    'Taux de reversement appliqué, en points de base ; NULL sans paiement en ligne';
COMMENT ON COLUMN orders.orders.paid_late IS 'Payée après l''expiration de la réservation du stock';
