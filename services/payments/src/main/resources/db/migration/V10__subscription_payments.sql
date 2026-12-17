-- Paiements d'abonnement : même table que les commandes, encaissés sur le compte Jèko de Butiki du pays.

ALTER TABLE payments.payments ADD COLUMN platform_country char(2);

ALTER TABLE payments.payments ADD CONSTRAINT ck_payments_platform_country
    CHECK ((purpose = 'SUBSCRIPTION') = (platform_country IS NOT NULL));

COMMENT ON COLUMN payments.payments.order_id IS
    'Commande, ou échéance d''abonnement si purpose = SUBSCRIPTION';
COMMENT ON COLUMN payments.payments.order_number IS
    'Numéro de la commande, ou libellé de la période si purpose = SUBSCRIPTION';
COMMENT ON COLUMN payments.payments.platform_country IS
    'Pays du compte Jèko de Butiki qui encaisse (abonnements) ; vide pour une commande';
