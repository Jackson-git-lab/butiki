-- Déconnexion d'un appareil par la personne elle-même, notée au journal de sécurité.
ALTER TABLE identity.sessions DROP CONSTRAINT ck_sessions_revoked_reason;
ALTER TABLE identity.sessions ADD CONSTRAINT ck_sessions_revoked_reason
    CHECK (revoked_reason IN ('LOGOUT', 'REUSE_DETECTED', 'ACCOUNT_SUSPENDED', 'PHONE_CHANGED', 'ACCOUNT_ERASED',
                              'REVOKED_BY_USER'));

ALTER TABLE identity.security_events DROP CONSTRAINT ck_security_events_type;
ALTER TABLE identity.security_events ADD CONSTRAINT ck_security_events_type CHECK (type IN (
    'MFA_ENABLED', 'MFA_DISABLED', 'MFA_RESET_BY_SUPPORT', 'MFA_VERIFIED', 'MFA_FAILED', 'MFA_LOCKED',
    'RECOVERY_CODE_USED', 'RECOVERY_CODES_REGENERATED', 'STEP_UP', 'SESSION_REVOKED'));

COMMENT ON TABLE identity.security_events IS
    'Journal de sécurité en ajout seul (validation en deux étapes, appareils déconnectés) ; purge au-delà d''un an';
