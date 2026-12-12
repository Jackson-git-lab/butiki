-- Copie, par boutique, de l'état du paiement en ligne annoncé par Paiements (payments.account.changed) :
-- le checkout ne le propose que s'il est READY.

CREATE TABLE orders.online_payment_status (
    shop_id    uuid        NOT NULL,
    status     text        NOT NULL,
    changed_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_online_payment_status PRIMARY KEY (shop_id),
    CONSTRAINT ck_online_payment_status_status CHECK (status IN ('NONE', 'PENDING', 'READY', 'SUSPENDED'))
);

COMMENT ON TABLE orders.online_payment_status IS 'Sans ligne : pas de paiement en ligne';
COMMENT ON COLUMN orders.online_payment_status.changed_at IS
    'Date de l''événement appliqué : un message plus ancien, arrivé après, est ignoré';

CREATE TRIGGER trg_online_payment_status_updated_at
    BEFORE UPDATE ON orders.online_payment_status
    FOR EACH ROW EXECUTE FUNCTION orders.set_updated_at();

ALTER TABLE orders.online_payment_status ENABLE ROW LEVEL SECURITY;
ALTER TABLE orders.online_payment_status FORCE ROW LEVEL SECURITY;
CREATE POLICY pol_online_payment_status_isolation ON orders.online_payment_status
    USING (shop_id = orders.current_shop_id()) WITH CHECK (shop_id = orders.current_shop_id());
