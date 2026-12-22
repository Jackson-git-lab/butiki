-- Catalogue des fonctions incluses dans chaque offre. Une ligne = fonction incluse ; les plafonds (produits,
-- employés) restent sur subscriptions.plans. Les prix de chaque offre sont dans plan_prices.
CREATE TABLE subscriptions.plan_features (
    plan_code  text        NOT NULL,
    feature    text        NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_plan_features PRIMARY KEY (plan_code, feature),
    CONSTRAINT fk_plan_features_plans FOREIGN KEY (plan_code) REFERENCES subscriptions.plans (code),
    CONSTRAINT ck_plan_features_feature CHECK (feature ~ '^[A-Z][A-Z_]*$')
);

COMMENT ON TABLE subscriptions.plan_features IS
    'Fonctions incluses dans chaque offre (par exemple CSV_IMPORT, ADVANCED_SEARCH), sans Row-Level Security : aucune donnée de boutique';

-- Offres Pro et Business, préparées mais non proposées (active = false) tant que la vente n'est pas ouverte.
-- max_products doit rester positif : 1 000 000 tient lieu de « sans plafond ».
INSERT INTO subscriptions.plans (code, name, max_products, max_staff, period_months, active, csv_import)
VALUES ('PRO', 'Pro', 1000000, 3, 1, false, true),
       ('BUSINESS', 'Business', 1000000, 10, 1, false, true)
ON CONFLICT (code) DO NOTHING;

-- Les offres qui avaient déjà l'import CSV (colonne csv_import) le gardent dans le catalogue.
INSERT INTO subscriptions.plan_features (plan_code, feature)
SELECT code, 'CSV_IMPORT' FROM subscriptions.plans WHERE csv_import
ON CONFLICT DO NOTHING;

INSERT INTO subscriptions.plan_features (plan_code, feature)
VALUES ('PRO', 'ADVANCED_SEARCH'),
       ('BUSINESS', 'ADVANCED_SEARCH'),
       ('ESSENTIEL', 'PROMO_CODES'),
       ('PRO', 'PROMO_CODES'),
       ('BUSINESS', 'PROMO_CODES'),
       ('PRO', 'WHATSAPP'),
       ('BUSINESS', 'WHATSAPP'),
       ('PRO', 'CUSTOM_DOMAIN'),
       ('BUSINESS', 'CUSTOM_DOMAIN'),
       ('BUSINESS', 'PICKUP'),
       ('BUSINESS', 'ACCOUNTING')
ON CONFLICT DO NOTHING;

-- Prix. Essentiel est aussi vendu en XAF (Cameroun) au même montant qu'en XOF : les deux francs CFA sont à parité.
-- Pro et Business reprennent les prix annoncés sur le site (15 000 et 40 000 FCFA par mois).
-- GNF, GMD, SLE et UGX : aucun prix tant que le propriétaire n'a pas décidé (ordres de grandeur dans docs/donnees.md).
INSERT INTO subscriptions.plan_prices (plan_code, currency, amount, valid_from)
VALUES ('ESSENTIEL', 'XAF', 5000, '2026-01-01T00:00:00Z'),
       ('PRO', 'XOF', 15000, '2026-01-01T00:00:00Z'),
       ('PRO', 'XAF', 15000, '2026-01-01T00:00:00Z'),
       ('BUSINESS', 'XOF', 40000, '2026-01-01T00:00:00Z'),
       ('BUSINESS', 'XAF', 40000, '2026-01-01T00:00:00Z');
