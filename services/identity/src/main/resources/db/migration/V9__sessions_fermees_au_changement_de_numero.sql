-- Changer de numéro de connexion ferme les autres sessions du compte.
ALTER TABLE identity.sessions DROP CONSTRAINT ck_sessions_revoked_reason;
ALTER TABLE identity.sessions ADD CONSTRAINT ck_sessions_revoked_reason
    CHECK (revoked_reason IN ('LOGOUT', 'REUSE_DETECTED', 'ACCOUNT_SUSPENDED', 'PHONE_CHANGED'));
