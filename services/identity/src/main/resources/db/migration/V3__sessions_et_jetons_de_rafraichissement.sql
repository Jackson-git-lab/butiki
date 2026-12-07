-- Sessions (une par appareil connecté) et jetons de rafraîchissement.
-- Conventions : docs/donnees.md

-- Une session naît à la connexion et dure tant que ses jetons de rafraîchissement sont utilisés.
-- Tous les jetons successifs d'une session forment une « famille » : si un jeton déjà utilisé revient,
-- quelqu'un l'a copié, et toute la session est révoquée.
CREATE TABLE identity.sessions (
    id             uuid        NOT NULL,
    account_id     uuid        NOT NULL,
    shop_id        uuid,
    user_agent     text,
    last_used_at   timestamptz NOT NULL,
    expires_at     timestamptz NOT NULL,
    revoked_at     timestamptz,
    revoked_reason text,
    created_at     timestamptz NOT NULL DEFAULT now(),
    updated_at     timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_sessions PRIMARY KEY (id),
    CONSTRAINT fk_sessions_accounts FOREIGN KEY (account_id)
        REFERENCES identity.accounts (id) ON DELETE CASCADE,
    CONSTRAINT ck_sessions_revoked_reason CHECK (revoked_reason IN ('LOGOUT', 'REUSE_DETECTED', 'ACCOUNT_SUSPENDED')),
    CONSTRAINT ck_sessions_revocation CHECK ((revoked_at IS NULL) = (revoked_reason IS NULL))
);

-- Appareils connectés d'un compte.
CREATE INDEX ix_sessions_account_id ON identity.sessions (account_id);
-- Purge des sessions expirées.
CREATE INDEX ix_sessions_expires_at ON identity.sessions (expires_at);

CREATE TRIGGER trg_sessions_updated_at
    BEFORE UPDATE ON identity.sessions
    FOR EACH ROW EXECUTE FUNCTION identity.set_updated_at();

COMMENT ON TABLE identity.sessions IS 'Session ouverte sur un appareil ; shop_id = boutique choisie pour les jetons';

-- Seule l'empreinte SHA-256 du jeton est enregistrée : une copie de la base ne permet pas de se connecter.
-- used_at IS NULL : jeton courant de la session ; sinon, jeton déjà échangé.
CREATE TABLE identity.refresh_tokens (
    token_hash bytea       NOT NULL,
    session_id uuid        NOT NULL,
    expires_at timestamptz NOT NULL,
    used_at    timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_refresh_tokens PRIMARY KEY (token_hash),
    CONSTRAINT fk_refresh_tokens_sessions FOREIGN KEY (session_id)
        REFERENCES identity.sessions (id) ON DELETE CASCADE,
    CONSTRAINT ck_refresh_tokens_hash_length CHECK (octet_length(token_hash) = 32)
);

CREATE INDEX ix_refresh_tokens_session_id ON identity.refresh_tokens (session_id);
CREATE INDEX ix_refresh_tokens_expires_at ON identity.refresh_tokens (expires_at);

CREATE TRIGGER trg_refresh_tokens_updated_at
    BEFORE UPDATE ON identity.refresh_tokens
    FOR EACH ROW EXECUTE FUNCTION identity.set_updated_at();

COMMENT ON TABLE identity.refresh_tokens IS
    'Jetons de rafraîchissement (empreinte SHA-256) ; used_at renseigné = jeton déjà échangé';
