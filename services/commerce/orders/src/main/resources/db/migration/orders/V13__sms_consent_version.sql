-- Preuve du consentement SMS : version du libellé que le client a vu en cochant la case à la commande.
-- La date du consentement et le canal (SMS) sont déjà portés par la fiche client.

ALTER TABLE orders.shop_customers
    ADD COLUMN sms_consent_version text,
    ADD CONSTRAINT ck_shop_customers_sms_consent_version CHECK (
        sms_consent_version IS NULL OR (sms_marketing_consent AND sms_consent_version ~ '^[A-Za-z0-9._-]{1,40}$'));

COMMENT ON COLUMN orders.shop_customers.sms_consent_version IS
    'Version du libellé de la case SMS vue par le client ; NULL sans consentement ou sans version transmise';
