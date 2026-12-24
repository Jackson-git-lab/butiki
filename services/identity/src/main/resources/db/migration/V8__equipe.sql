-- Équipe d'une boutique : profil des employés, invitations et journal.
-- Conventions : docs/donnees.md

ALTER TABLE identity.shop_memberships
    -- Vide pour le propriétaire ; un employé sans profil n'a aucune permission.
    ADD COLUMN staff_profile text,
    -- Nom donné par le propriétaire.
    ADD COLUMN display_name  text,
    -- Copie du nom de la boutique, pour le choix de boutique.
    ADD COLUMN shop_name     text,
    ADD CONSTRAINT ck_shop_memberships_profile
        CHECK (staff_profile IN ('SELLER', 'ORDER_PREPARER', 'MANAGER')),
    ADD CONSTRAINT ck_shop_memberships_owner_profile
        CHECK (role = 'SHOP_STAFF' OR staff_profile IS NULL);

COMMENT ON COLUMN identity.shop_memberships.staff_profile IS 'SELLER, ORDER_PREPARER ou MANAGER ; vide pour le propriétaire';

-- Invitations. Seule l'empreinte SHA-256 du jeton est gardée ; le contact est effacé dès que l'invitation n'est plus
-- en attente. Pas de RLS dans Identité : chaque requête filtre sur shop_id.
CREATE TABLE identity.shop_invitations (
    shop_id       uuid        NOT NULL,
    id            uuid        NOT NULL,
    token_hash    bytea       NOT NULL,
    email         text,
    phone         text,
    display_name  text        NOT NULL,
    shop_name     text        NOT NULL,
    staff_profile text        NOT NULL,
    status        text        NOT NULL DEFAULT 'PENDING',
    invited_by    uuid        NOT NULL,
    accepted_by   uuid,
    send_count    integer     NOT NULL DEFAULT 1,
    last_sent_at  timestamptz NOT NULL,
    expires_at    timestamptz NOT NULL,
    created_at    timestamptz NOT NULL DEFAULT now(),
    updated_at    timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_shop_invitations PRIMARY KEY (shop_id, id),
    CONSTRAINT ck_shop_invitations_token_hash CHECK (octet_length(token_hash) = 32),
    CONSTRAINT ck_shop_invitations_one_contact CHECK (email IS NULL OR phone IS NULL),
    CONSTRAINT ck_shop_invitations_contact_while_pending
        CHECK ((status = 'PENDING') = (email IS NOT NULL OR phone IS NOT NULL)),
    CONSTRAINT ck_shop_invitations_email_lowercase CHECK (email = lower(email) AND email LIKE '%_@_%'),
    CONSTRAINT ck_shop_invitations_phone_e164 CHECK (phone ~ '^\+[1-9][0-9]{7,14}$'),
    CONSTRAINT ck_shop_invitations_display_name CHECK (char_length(display_name) BETWEEN 1 AND 80),
    CONSTRAINT ck_shop_invitations_profile CHECK (staff_profile IN ('SELLER', 'ORDER_PREPARER', 'MANAGER')),
    CONSTRAINT ck_shop_invitations_status CHECK (status IN ('PENDING', 'ACCEPTED', 'CANCELLED', 'EXPIRED')),
    CONSTRAINT ck_shop_invitations_send_count CHECK (send_count >= 1),
    CONSTRAINT uq_shop_invitations_token_hash UNIQUE (token_hash)
);

-- Une seule invitation en attente par contact et par boutique.
CREATE UNIQUE INDEX uq_shop_invitations_pending_email
    ON identity.shop_invitations (shop_id, email)
    WHERE status = 'PENDING';
CREATE UNIQUE INDEX uq_shop_invitations_pending_phone
    ON identity.shop_invitations (shop_id, phone)
    WHERE status = 'PENDING';
-- Purge des invitations expirées.
CREATE INDEX ix_shop_invitations_pending_expiry
    ON identity.shop_invitations (expires_at)
    WHERE status = 'PENDING';

CREATE TRIGGER trg_shop_invitations_updated_at
    BEFORE UPDATE ON identity.shop_invitations
    FOR EACH ROW EXECUTE FUNCTION identity.set_updated_at();

COMMENT ON TABLE identity.shop_invitations IS 'Invitations d''employés, à usage unique';

-- Journal de l'équipe, en ajout seul : aucun nom ni contact.
CREATE TABLE identity.shop_team_events (
    shop_id       uuid        NOT NULL,
    id            uuid        NOT NULL,
    actor_id      uuid        NOT NULL,
    subject_id    uuid,
    invitation_id uuid,
    type          text        NOT NULL,
    old_profile   text,
    new_profile   text,
    created_at    timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_shop_team_events PRIMARY KEY (shop_id, id),
    CONSTRAINT ck_shop_team_events_type
        CHECK (type IN ('INVITED', 'RESENT', 'CANCELLED', 'JOINED', 'PROFILE_CHANGED', 'REMOVED', 'LEFT')),
    CONSTRAINT ck_shop_team_events_old_profile CHECK (old_profile IN ('SELLER', 'ORDER_PREPARER', 'MANAGER')),
    CONSTRAINT ck_shop_team_events_new_profile CHECK (new_profile IN ('SELLER', 'ORDER_PREPARER', 'MANAGER'))
);

CREATE INDEX ix_shop_team_events_created_at ON identity.shop_team_events (shop_id, created_at);

CREATE FUNCTION identity.refuse_shop_team_event_change() RETURNS trigger
    LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'identity.shop_team_events est en ajout seul (% refusé)', TG_OP;
END;
$$;

CREATE TRIGGER trg_shop_team_events_append_only
    BEFORE UPDATE OR DELETE ON identity.shop_team_events
    FOR EACH ROW EXECUTE FUNCTION identity.refuse_shop_team_event_change();

COMMENT ON TABLE identity.shop_team_events IS 'Qui a invité, retiré ou changé quel employé, en ajout seul';
