-- Import CSV de produits : fonction des offres Pro et Business. Les offres sans cette fonction restent à false.
ALTER TABLE subscriptions.plans
    ADD COLUMN csv_import boolean NOT NULL DEFAULT false;

UPDATE subscriptions.plans SET csv_import = true WHERE code IN ('PRO', 'BUSINESS');

COMMENT ON COLUMN subscriptions.plans.csv_import IS 'L''offre inclut l''import de produits par fichier CSV';
