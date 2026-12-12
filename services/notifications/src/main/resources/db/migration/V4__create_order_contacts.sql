-- Projection locale du contact d'une commande, remplie depuis commerce.order.created : les événements de statut
-- ne portent que l'identifiant de la commande. Purgée après 90 jours (RetentionJob).

CREATE TABLE notifications.order_contacts (
    shop_id    uuid        NOT NULL,
    order_id   uuid        NOT NULL,
    phone      text        NOT NULL,
    locale     text        NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_order_contacts PRIMARY KEY (shop_id, order_id),
    CONSTRAINT ck_order_contacts_locale CHECK (locale IN ('fr', 'en'))
);

CREATE INDEX ix_order_contacts_created_at ON notifications.order_contacts (created_at);

CREATE TRIGGER trg_order_contacts_updated_at
    BEFORE UPDATE ON notifications.order_contacts
    FOR EACH ROW EXECUTE FUNCTION notifications.set_updated_at();

COMMENT ON TABLE notifications.order_contacts IS 'Téléphone et langue du client de chaque commande, pour les messages de suivi';
COMMENT ON COLUMN notifications.order_contacts.phone IS 'Numéro du client, format E.164';
COMMENT ON COLUMN notifications.order_contacts.locale IS 'Langue des messages : celle du pays de l''indicatif (fr ou en)';
