-- Socle commun du schéma subscriptions : fonction de mise à jour de updated_at.
-- Conventions : docs/donnees.md

CREATE FUNCTION subscriptions.set_updated_at() RETURNS trigger
    LANGUAGE plpgsql AS $$
BEGIN
    NEW.updated_at := now();
    RETURN NEW;
END;
$$;

COMMENT ON FUNCTION subscriptions.set_updated_at() IS
    'Déclencheur BEFORE UPDATE : met updated_at à l''heure de la transaction';
