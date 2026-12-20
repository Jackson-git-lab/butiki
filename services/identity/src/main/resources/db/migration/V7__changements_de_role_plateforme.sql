-- Journal des changements de rôle de l'équipe Butiki (SUPPORT, ADMIN), en ajout seul.
-- Conventions : docs/donnees.md

-- Pas de clé étrangère : le journal survit à la suppression d'un compte. L'adresse IP n'est jamais gardée, seulement
-- son empreinte HMAC. old_role et new_role vides = aucun rôle de plateforme.
CREATE TABLE identity.platform_role_changes (
    id         uuid        NOT NULL,
    actor_id   uuid        NOT NULL,
    account_id uuid        NOT NULL,
    old_role   text,
    new_role   text,
    ip_hash    bytea,
    created_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_platform_role_changes PRIMARY KEY (id),
    CONSTRAINT ck_platform_role_changes_old_role CHECK (old_role IN ('SUPPORT', 'ADMIN')),
    CONSTRAINT ck_platform_role_changes_new_role CHECK (new_role IN ('SUPPORT', 'ADMIN')),
    CONSTRAINT ck_platform_role_changes_differs CHECK (old_role IS DISTINCT FROM new_role)
);

CREATE INDEX ix_platform_role_changes_account_id_created_at ON identity.platform_role_changes (account_id, created_at);

-- Ni modification ni suppression, jamais.
CREATE FUNCTION identity.refuse_platform_role_change_edit() RETURNS trigger
    LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'identity.platform_role_changes est en ajout seul (% refusé)', TG_OP;
END;
$$;

CREATE TRIGGER trg_platform_role_changes_append_only
    BEFORE UPDATE OR DELETE ON identity.platform_role_changes
    FOR EACH ROW EXECUTE FUNCTION identity.refuse_platform_role_change_edit();

COMMENT ON TABLE identity.platform_role_changes IS
    'Qui a changé le rôle de plateforme de quel compte, en ajout seul';
COMMENT ON COLUMN identity.platform_role_changes.actor_id IS 'Compte ADMIN qui a fait le changement';
COMMENT ON COLUMN identity.platform_role_changes.ip_hash IS 'Empreinte HMAC de l''adresse IP, jamais l''adresse';
