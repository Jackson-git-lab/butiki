-- Économie de SMS : après l'accusé de réception, un seul message de suivi par commande.

ALTER TABLE notifications.order_contacts
    ADD COLUMN follow_up_sms_at timestamptz;

COMMENT ON COLUMN notifications.order_contacts.follow_up_sms_at IS
    'Date de mise en file du seul SMS de suivi (expédition ou annulation) ; NULL tant qu''aucun n''est parti';
