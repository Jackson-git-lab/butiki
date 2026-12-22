-- Retenue de reversement pour risque : ajout seul, les décisions et dossiers existants ne changent pas.
-- La retenue d'une boutique tient dans une seule colonne ; ce qui la pose, la lève ou la prolonge est écrit dans le
-- journal des décisions (ajout seul), jamais ailleurs.

ALTER TABLE payments.merchant_accounts ADD COLUMN risk_hold_until timestamptz;

COMMENT ON COLUMN payments.merchant_accounts.risk_hold_until IS
    'Reversements retenus jusqu''à cette date pour risque ; sans effet sur payouts_hold_until (changement de numéro)';

-- would_hold : en mode observation, le dossier a atteint le palier REVIEW, la retenue aurait été posée.
-- hold_until  : fin de la retenue posée par le moteur à l'ouverture de ce dossier (trace, la valeur qui compte est celle du compte).
-- flagged_at  : l'alerte au commerçant a été publiée (une seule fois par dossier et par palier atteint).
ALTER TABLE payments.risk_cases
    ADD COLUMN would_hold boolean NOT NULL DEFAULT false,
    ADD COLUMN hold_until timestamptz,
    ADD COLUMN flagged_level text;

ALTER TABLE payments.risk_cases
    ADD CONSTRAINT ck_risk_cases_flagged_level CHECK (flagged_level IS NULL OR flagged_level IN ('MERCHANT', 'REVIEW'));

COMMENT ON COLUMN payments.risk_cases.would_hold IS 'Mode observation : le palier REVIEW a été atteint, la retenue aurait été posée';
COMMENT ON COLUMN payments.risk_cases.hold_until IS 'Fin de la retenue posée par le moteur pour ce dossier, sinon nul';
COMMENT ON COLUMN payments.risk_cases.flagged_level IS 'Plus haut palier déjà signalé au commerçant ; évite d''alerter deux fois';

ALTER TABLE payments.risk_decisions DROP CONSTRAINT ck_risk_decisions_action;
ALTER TABLE payments.risk_decisions ADD CONSTRAINT ck_risk_decisions_action CHECK (action IN
    ('NOTE', 'FALSE_POSITIVE', 'CONFIRMED', 'HOLD_PLACED', 'HOLD_RELEASED', 'HOLD_EXTENDED'));
