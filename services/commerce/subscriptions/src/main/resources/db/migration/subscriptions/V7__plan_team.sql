-- Les offres Pro et Business permettent d'ajouter des employés (le plafond reste plans.max_staff).
INSERT INTO subscriptions.plan_features (plan_code, feature)
VALUES ('PRO', 'TEAM'),
       ('BUSINESS', 'TEAM')
ON CONFLICT DO NOTHING;
