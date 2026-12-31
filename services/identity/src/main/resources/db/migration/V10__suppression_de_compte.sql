-- Suppression d'un compte : demandes, événements échangés avec Commerce et empreintes des contacts d'un commerçant banni.
-- Conventions : docs/donnees.md

-- Une demande survit au compte qu'elle efface : pas de clé étrangère. Elle ne porte que des identifiants, ce qui permet
-- de rejouer les effacements après une restauration.
CREATE TABLE identity.privacy_requests (
    id                uuid        NOT NULL,
    account_id        uuid        NOT NULL,
    status            text        NOT NULL,
    -- Codes d'attente ou de refus donnés par Commerce, jamais de texte libre.
    reasons           text[]      NOT NULL DEFAULT '{}',
    requested_at      timestamptz NOT NULL,
    execute_at        timestamptz NOT NULL,
    -- Dernière publication de identity.account.erasure-requested.
    announced_at      timestamptz,
    completed_at      timestamptz,
    cancel_token_hash bytea       NOT NULL,
    created_at        timestamptz NOT NULL DEFAULT now(),
    updated_at        timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_privacy_requests PRIMARY KEY (id),
    CONSTRAINT ck_privacy_requests_status
        CHECK (status IN ('REQUESTED', 'RUNNING', 'BLOCKED', 'COMPLETED', 'CANCELLED')),
    CONSTRAINT ck_privacy_requests_token_hash CHECK (octet_length(cancel_token_hash) = 32),
    CONSTRAINT uq_privacy_requests_token_hash UNIQUE (cancel_token_hash)
);

-- Une seule demande en cours par compte.
CREATE UNIQUE INDEX uq_privacy_requests_active
    ON identity.privacy_requests (account_id)
    WHERE status IN ('REQUESTED', 'RUNNING');
CREATE INDEX ix_privacy_requests_account ON identity.privacy_requests (account_id, requested_at DESC);
-- Demandes arrivées à échéance, puis relance de celles en cours.
CREATE INDEX ix_privacy_requests_due ON identity.privacy_requests (execute_at) WHERE status = 'REQUESTED';
CREATE INDEX ix_privacy_requests_running ON identity.privacy_requests (announced_at) WHERE status = 'RUNNING';

CREATE TRIGGER trg_privacy_requests_updated_at
    BEFORE UPDATE ON identity.privacy_requests
    FOR EACH ROW EXECUTE FUNCTION identity.set_updated_at();

COMMENT ON TABLE identity.privacy_requests IS 'Demandes de suppression de compte, sans donnée personnelle';

-- Empreinte HMAC des contacts d'un commerçant banni qui supprime son compte, gardée trois ans contre la fraude.
CREATE TABLE identity.banned_contact_fingerprints (
    fingerprint bytea       NOT NULL,
    created_at  timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_banned_contact_fingerprints PRIMARY KEY (fingerprint),
    CONSTRAINT ck_banned_contact_fingerprints_length CHECK (octet_length(fingerprint) = 32)
);

COMMENT ON TABLE identity.banned_contact_fingerprints IS
    'Empreintes des contacts d''un commerçant banni dont le compte a été supprimé ; jamais le contact';

-- Mêmes colonnes que les tables outbox de Commerce et de Paiements : le relais commun les lit toutes. Un événement de
-- compte ne concerne aucune boutique : shop_id est l'UUID nul.
CREATE TABLE identity.outbox_events (
    shop_id        uuid        NOT NULL,
    id             uuid        NOT NULL,
    type           text        NOT NULL,
    version        integer     NOT NULL,
    payload        jsonb       NOT NULL,
    correlation_id text,
    occurred_at    timestamptz NOT NULL DEFAULT now(),
    published_at   timestamptz,
    CONSTRAINT pk_outbox_events PRIMARY KEY (id)
);

CREATE INDEX ix_outbox_events_unpublished ON identity.outbox_events (occurred_at) WHERE published_at IS NULL;

COMMENT ON TABLE identity.outbox_events IS 'Événements d''Identité en attente de publication (patron outbox)';

CREATE TABLE identity.processed_events (
    consumer     text        NOT NULL,
    event_id     uuid        NOT NULL,
    processed_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_processed_events PRIMARY KEY (consumer, event_id)
);

CREATE INDEX ix_processed_events_processed_at ON identity.processed_events (processed_at);

COMMENT ON TABLE identity.processed_events IS
    'Événements déjà traités, par consommateur : livraison « au moins une fois », traitement une seule fois';

-- ERASING : la suppression a commencé, la connexion est fermée.
ALTER TABLE identity.accounts DROP CONSTRAINT ck_accounts_status;
ALTER TABLE identity.accounts ADD CONSTRAINT ck_accounts_status CHECK (status IN ('ACTIVE', 'SUSPENDED', 'ERASING'));

ALTER TABLE identity.sessions DROP CONSTRAINT ck_sessions_revoked_reason;
ALTER TABLE identity.sessions ADD CONSTRAINT ck_sessions_revoked_reason
    CHECK (revoked_reason IN ('LOGOUT', 'REUSE_DETECTED', 'ACCOUNT_SUSPENDED', 'PHONE_CHANGED', 'ACCOUNT_ERASED'));
