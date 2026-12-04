-- Socle commun du schéma notifications : fonction de mise à jour de updated_at.
-- Conventions : docs/donnees.md

CREATE FUNCTION notifications.set_updated_at() RETURNS trigger
    LANGUAGE plpgsql AS $$
BEGIN
    NEW.updated_at := now();
    RETURN NEW;
END;
$$;

COMMENT ON FUNCTION notifications.set_updated_at() IS
    'Déclencheur BEFORE UPDATE : met updated_at à l''heure de la transaction';
