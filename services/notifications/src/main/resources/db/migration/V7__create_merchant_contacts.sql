-- Contact du commerçant de chaque boutique, repris de commerce.order.created : les événements de reversement ne
-- portent que la boutique et la commande. Purgé après 90 jours sans commande (RetentionJob).

CREATE TABLE notifications.merchant_contacts (
    shop_id      uuid        NOT NULL,
    phone        text,
    email        text,
    shop_country text,
    created_at   timestamptz NOT NULL DEFAULT now(),
    updated_at   timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_merchant_contacts PRIMARY KEY (shop_id),
    CONSTRAINT ck_merchant_contacts_reachable CHECK (phone IS NOT NULL OR email IS NOT NULL)
);

CREATE INDEX ix_merchant_contacts_updated_at ON notifications.merchant_contacts (updated_at);

CREATE TRIGGER trg_merchant_contacts_updated_at
    BEFORE UPDATE ON notifications.merchant_contacts
    FOR EACH ROW EXECUTE FUNCTION notifications.set_updated_at();

COMMENT ON TABLE notifications.merchant_contacts IS 'Contact du commerçant, pour les messages sur ses paiements';
COMMENT ON COLUMN notifications.merchant_contacts.phone IS 'Numéro du commerçant, format E.164';
COMMENT ON COLUMN notifications.merchant_contacts.shop_country IS 'Pays de la boutique, qui fixe la langue';
