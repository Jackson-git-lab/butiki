-- Équipe interne : motif de chaque changement de rôle de plateforme, et journal des recherches d'un compte par son
-- adresse e-mail. Conventions : docs/donnees.md

-- Facultatif en base : les lignes anciennes n'en ont pas et la version précédente du service continue d'écrire.
ALTER TABLE identity.platform_role_changes
    ADD COLUMN reason text,
    ADD CONSTRAINT ck_platform_role_changes_reason CHECK (reason IS NULL OR char_length(reason) BETWEEN 3 AND 500);

-- Sans clé étrangère ni adresse : la recherche est gardée sous forme d'empreinte HMAC.
CREATE TABLE identity.account_searches (
    id         uuid        NOT NULL,
    actor_id   uuid        NOT NULL,
    email_hash bytea       NOT NULL,
    account_id uuid,
    ip_hash    bytea,
    created_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_account_searches PRIMARY KEY (id)
);

CREATE INDEX ix_account_searches_created_at ON identity.account_searches (created_at, id);

CREATE FUNCTION identity.refuse_account_search_edit() RETURNS trigger
    LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'identity.account_searches est en ajout seul (% refusé)', TG_OP;
END;
$$;

CREATE TRIGGER trg_account_searches_append_only
    BEFORE UPDATE OR DELETE ON identity.account_searches
    FOR EACH ROW EXECUTE FUNCTION identity.refuse_account_search_edit();

COMMENT ON TABLE identity.account_searches IS
    'Recherches d''un compte par adresse e-mail par un ADMIN, trouvé ou non, en ajout seul';
COMMENT ON COLUMN identity.account_searches.email_hash IS 'Empreinte HMAC de l''adresse cherchée, jamais l''adresse';
COMMENT ON COLUMN identity.account_searches.account_id IS 'Compte trouvé ; NULL : aucun';
