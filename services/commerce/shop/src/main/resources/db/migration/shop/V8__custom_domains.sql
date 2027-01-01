-- Domaines personnalisés des boutiques (offres Pro et Business). Le commerçant achète son domaine et le pointe vers
-- la plateforme ; Butiki vérifie la propriété (TXT) et l'adresse (CNAME, ou A/AAAA) avant de le servir.

CREATE TABLE shop.custom_domains (
    shop_id            uuid        NOT NULL,
    id                 uuid        NOT NULL,
    host               text        NOT NULL,
    is_primary         boolean     NOT NULL DEFAULT false,
    status             text        NOT NULL DEFAULT 'PENDING',
    verification_token text        NOT NULL,
    verified_at        timestamptz,
    last_checked_at    timestamptz,
    failing_since      timestamptz,
    last_problem       text,
    created_at         timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_custom_domains PRIMARY KEY (shop_id, id),
    CONSTRAINT uq_custom_domains_shop_host UNIQUE (shop_id, host),
    CONSTRAINT ck_custom_domains_host CHECK (host = lower(host) AND char_length(host) BETWEEN 4 AND 253),
    CONSTRAINT ck_custom_domains_status CHECK (status IN ('PENDING', 'ACTIVE', 'FAILING', 'DISABLED')),
    CONSTRAINT ck_custom_domains_failing CHECK ((status = 'FAILING') = (failing_since IS NOT NULL))
);

COMMENT ON TABLE shop.custom_domains IS 'Domaines personnalisés des boutiques, deux au plus ; effacés avec la boutique';
COMMENT ON COLUMN shop.custom_domains.host IS 'Nom d''hôte en minuscules et punycode';
COMMENT ON COLUMN shop.custom_domains.is_primary IS 'Adresse canonique de la boutique, tant que le domaine est servi';
COMMENT ON COLUMN shop.custom_domains.status IS
    'PENDING (à prouver), ACTIVE, FAILING (contrôle en échec, encore servi), DISABLED (7 jours d''échec)';
COMMENT ON COLUMN shop.custom_domains.verification_token IS 'Valeur attendue dans l''enregistrement TXT ; publiée par le DNS';
COMMENT ON COLUMN shop.custom_domains.last_problem IS 'Problèmes du dernier contrôle, séparés par des virgules';

-- Une demande non prouvée ne bloque pas le vrai titulaire : seul un domaine servi est unique.
CREATE UNIQUE INDEX uq_custom_domains_served_host ON shop.custom_domains (host)
    WHERE status IN ('ACTIVE', 'FAILING');
CREATE UNIQUE INDEX uq_custom_domains_primary ON shop.custom_domains (shop_id) WHERE is_primary;
CREATE INDEX ix_custom_domains_to_check ON shop.custom_domains (last_checked_at) WHERE status <> 'DISABLED';

ALTER TABLE shop.custom_domains ENABLE ROW LEVEL SECURITY;
ALTER TABLE shop.custom_domains FORCE ROW LEVEL SECURITY;

CREATE POLICY pol_custom_domains_isolation ON shop.custom_domains
    USING (shop_id = shop.current_shop_id())
    WITH CHECK (shop_id = shop.current_shop_id());

-- Avant de connaître la boutique : la transaction qui nomme un domaine (app.domain_host) lit sa ligne servie, et elle
-- seule, en lecture.
CREATE FUNCTION shop.domain_host() RETURNS text
    LANGUAGE sql STABLE AS $$
SELECT nullif(current_setting('app.domain_host', true), '')
$$;

COMMENT ON FUNCTION shop.domain_host() IS 'Domaine dont la transaction cherche la boutique (app.domain_host)';

CREATE POLICY pol_custom_domains_by_host ON shop.custom_domains
    FOR SELECT
    USING (host = shop.domain_host() AND status IN ('ACTIVE', 'FAILING'));

-- La tâche de contrôle parcourt tous les domaines, en lecture seule ; elle écrit ensuite boutique par boutique.
CREATE POLICY pol_custom_domains_platform_read ON shop.custom_domains
    FOR SELECT
    USING (shop.platform_read());
