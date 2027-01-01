-- Portée d'une session : ouverte depuis la vitrine d'une boutique, elle n'a que les droits d'un acheteur, même pour
-- un commerçant ou un membre de l'équipe. La valeur par défaut couvre les sessions existantes et l'ancienne version
-- pendant la bascule.
ALTER TABLE identity.sessions
    ADD COLUMN scope text NOT NULL DEFAULT 'FULL',
    ADD CONSTRAINT ck_sessions_scope CHECK (scope IN ('FULL', 'STOREFRONT'));
