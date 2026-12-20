-- Validation en deux étapes (code à 6 chiffres d'une application d'authentification) et codes de secours.
-- Conventions : docs/donnees.md

-- Secret TOTP d'un compte. Il est chiffré (AES-256-GCM) : nonce 12 octets + secret 20 octets + étiquette 16 octets.
-- confirmed_at vide = activation en cours : le secret a été montré mais aucun code n'a encore prouvé que
-- l'application l'a enregistré ; il expire alors à setup_expires_at.
CREATE TABLE identity.totp_credentials (
    account_id        uuid        NOT NULL,
    secret_ciphertext bytea       NOT NULL,
    key_version       integer     NOT NULL,
    confirmed_at      timestamptz,
    setup_expires_at  timestamptz,
    last_used_step    bigint      NOT NULL DEFAULT 0,
    created_at        timestamptz NOT NULL DEFAULT now(),
    updated_at        timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_totp_credentials PRIMARY KEY (account_id),
    CONSTRAINT fk_totp_credentials_accounts FOREIGN KEY (account_id)
        REFERENCES identity.accounts (id) ON DELETE CASCADE,
    CONSTRAINT ck_totp_credentials_secret_length CHECK (octet_length(secret_ciphertext) = 48),
    CONSTRAINT ck_totp_credentials_setup CHECK ((confirmed_at IS NULL) = (setup_expires_at IS NOT NULL))
);

-- Rechiffrement des lignes dont la clé n'est plus la clé active.
CREATE INDEX ix_totp_credentials_key_version ON identity.totp_credentials (key_version);

CREATE TRIGGER trg_totp_credentials_updated_at
    BEFORE UPDATE ON identity.totp_credentials
    FOR EACH ROW EXECUTE FUNCTION identity.set_updated_at();

COMMENT ON TABLE identity.totp_credentials IS
    'Secret TOTP chiffré d''un compte ; confirmed_at vide = activation en cours';
COMMENT ON COLUMN identity.totp_credentials.secret_ciphertext IS
    'Nonce (12 octets) + secret (20 octets) + étiquette GCM (16 octets) ; l''identifiant du compte est une donnée associée';
COMMENT ON COLUMN identity.totp_credentials.key_version IS 'Version de la clé qui a chiffré le secret';
COMMENT ON COLUMN identity.totp_credentials.setup_expires_at IS 'Fin de l''activation en cours ; vide une fois confirmée';
COMMENT ON COLUMN identity.totp_credentials.last_used_step IS
    'Dernier pas de 30 s accepté : un code déjà utilisé ne sert pas deux fois';

-- Codes de secours : seule l'empreinte HMAC-SHA256 est gardée. Un code utilisé reste en place, marqué.
CREATE TABLE identity.recovery_codes (
    account_id uuid        NOT NULL,
    code_hash  bytea       NOT NULL,
    used_at    timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_recovery_codes PRIMARY KEY (account_id, code_hash),
    CONSTRAINT fk_recovery_codes_accounts FOREIGN KEY (account_id)
        REFERENCES identity.accounts (id) ON DELETE CASCADE,
    CONSTRAINT ck_recovery_codes_hash_length CHECK (octet_length(code_hash) = 32)
);

COMMENT ON TABLE identity.recovery_codes IS
    'Codes de secours à usage unique (empreinte HMAC-SHA256) ; used_at renseigné = code déjà utilisé';

-- Comment la session a été ouverte (sms, email, google, puis otp, recovery, mfa) et quand la personne s'est
-- authentifiée pour la dernière fois (vide : à la création de la session).
ALTER TABLE identity.sessions
    ADD COLUMN amr              text[]      NOT NULL DEFAULT '{}',
    ADD COLUMN authenticated_at timestamptz,
    ADD CONSTRAINT ck_sessions_amr CHECK (amr <@ ARRAY['sms', 'email', 'google', 'otp', 'recovery', 'mfa']);

COMMENT ON COLUMN identity.sessions.amr IS 'Méthodes d''authentification de la session (claim amr)';
COMMENT ON COLUMN identity.sessions.authenticated_at IS 'Dernière authentification ; vide = created_at';

-- Journal de sécurité, en ajout seul. Pas de clé étrangère : il survit à la suppression du compte, et la
-- suppression en cascade serait de toute façon refusée par le déclencheur. L'adresse IP n'est jamais gardée,
-- seulement son empreinte HMAC.
CREATE TABLE identity.security_events (
    id         uuid        NOT NULL,
    account_id uuid        NOT NULL,
    session_id uuid,
    type       text        NOT NULL,
    ip_hash    bytea,
    user_agent text,
    created_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_security_events PRIMARY KEY (id),
    CONSTRAINT ck_security_events_type CHECK (type IN (
        'MFA_ENABLED', 'MFA_DISABLED', 'MFA_RESET_BY_SUPPORT', 'MFA_VERIFIED', 'MFA_FAILED', 'MFA_LOCKED',
        'RECOVERY_CODE_USED', 'RECOVERY_CODES_REGENERATED', 'STEP_UP'))
);

CREATE INDEX ix_security_events_account_id_created_at ON identity.security_events (account_id, created_at);

-- Aucune modification ; seule la purge des lignes de plus d'un an peut supprimer.
CREATE FUNCTION identity.refuse_security_event_change() RETURNS trigger
    LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'DELETE' AND OLD.created_at < now() - interval '1 year' THEN
        RETURN OLD;
    END IF;
    RAISE EXCEPTION 'identity.security_events est en ajout seul (% refusé)', TG_OP;
END;
$$;

CREATE TRIGGER trg_security_events_append_only
    BEFORE UPDATE OR DELETE ON identity.security_events
    FOR EACH ROW EXECUTE FUNCTION identity.refuse_security_event_change();

COMMENT ON TABLE identity.security_events IS
    'Journal de sécurité en ajout seul (validation en deux étapes) ; purge au-delà d''un an';
COMMENT ON COLUMN identity.security_events.ip_hash IS 'Empreinte HMAC de l''adresse IP, jamais l''adresse';
