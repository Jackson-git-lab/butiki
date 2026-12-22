-- Modération des boutiques par l'équipe de la plateforme : statut, journal en ajout seul et événements.
-- Décisions : ADR 0025 (rôles et authentification de l'administration). Conventions : docs/donnees.md

-- Orthogonal au statut de publication (DRAFT, PUBLISHED…) : lever une suspension rend la boutique à l'état où elle
-- était, sans rien republier ni dépublier. Les lignes existantes restent ACTIVE.
ALTER TABLE shop.shops
    ADD COLUMN moderation_status text        NOT NULL DEFAULT 'ACTIVE',
    ADD COLUMN moderated_at      timestamptz,
    ADD COLUMN moderation_reason text,
    ADD COLUMN moderated_by      uuid,
    ADD CONSTRAINT ck_shops_moderation_status CHECK (moderation_status IN ('ACTIVE', 'SUSPENDED', 'BANNED')),
    ADD CONSTRAINT ck_shops_moderation_trace CHECK (
        moderation_status = 'ACTIVE'
        OR (moderated_at IS NOT NULL AND moderation_reason IS NOT NULL AND moderated_by IS NOT NULL));

COMMENT ON COLUMN shop.shops.moderation_status IS
    'ACTIVE, SUSPENDED ou BANNED (décision de la plateforme) : la vitrine, le panier et les commandes sont fermés sauf ACTIVE ; rien n''est supprimé';
COMMENT ON COLUMN shop.shops.moderated_at IS 'Date de la dernière décision de modération, levée comprise';
COMMENT ON COLUMN shop.shops.moderation_reason IS 'Motif de la dernière décision (3 à 500 caractères) ; jamais publié ni envoyé en événement';
COMMENT ON COLUMN shop.shops.moderated_by IS
    'Compte de l''équipe auteur de la dernière décision (identifiant interne Identité, sans clé étrangère entre bases)';

CREATE INDEX ix_shops_moderation ON shop.shops (moderation_status, created_at DESC);

-- La liste d'administration parcourt toutes les boutiques : en lecture seule, et seulement quand la transaction le
-- demande (app.platform_read = on, posé par le code d'administration). Écrire reste réservé à la boutique courante.
CREATE FUNCTION shop.platform_read() RETURNS boolean
    LANGUAGE sql STABLE AS $$
SELECT coalesce(current_setting('app.platform_read', true), '') = 'on'
$$;

COMMENT ON FUNCTION shop.platform_read() IS
    'Vrai quand la transaction a demandé la lecture de toutes les boutiques (administration de la plateforme)';

CREATE POLICY pol_shops_platform_read ON shop.shops
    FOR SELECT
    USING (shop.platform_read());

CREATE FUNCTION shop.refuse_change() RETURNS trigger
    LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'shop.% est en ajout seul : % refusé', TG_TABLE_NAME, TG_OP;
END;
$$;

-- Journal des décisions : une ligne par suspension, bannissement ou réactivation. Sans clé étrangère, pour survivre
-- à la boutique ; aucun e-mail ni nom, seulement l'identifiant interne du compte auteur.
CREATE TABLE shop.moderation_log (
    id               uuid        NOT NULL,
    shop_id          uuid        NOT NULL,
    action           text        NOT NULL,
    previous_status  text        NOT NULL,
    new_status       text        NOT NULL,
    reason           text        NOT NULL,
    actor_account_id uuid        NOT NULL,
    created_at       timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_moderation_log PRIMARY KEY (id),
    CONSTRAINT ck_moderation_log_action CHECK (action IN ('SUSPEND', 'BAN', 'REACTIVATE')),
    CONSTRAINT ck_moderation_log_previous CHECK (previous_status IN ('ACTIVE', 'SUSPENDED', 'BANNED')),
    CONSTRAINT ck_moderation_log_new CHECK (new_status IN ('ACTIVE', 'SUSPENDED', 'BANNED')),
    CONSTRAINT ck_moderation_log_reason CHECK (char_length(reason) BETWEEN 3 AND 500)
);

COMMENT ON TABLE shop.moderation_log IS
    'Décisions de modération en ajout seul (un déclencheur refuse UPDATE et DELETE) ; auteur : identifiant interne, jamais d''e-mail';

CREATE INDEX ix_moderation_log_shop ON shop.moderation_log (shop_id, created_at DESC);

CREATE TRIGGER trg_moderation_log_append_only
    BEFORE UPDATE OR DELETE ON shop.moderation_log
    FOR EACH ROW EXECUTE FUNCTION shop.refuse_change();

ALTER TABLE shop.moderation_log ENABLE ROW LEVEL SECURITY;
ALTER TABLE shop.moderation_log FORCE ROW LEVEL SECURITY;

CREATE POLICY pol_moderation_log_isolation ON shop.moderation_log
    USING (shop_id = shop.current_shop_id())
    WITH CHECK (shop_id = shop.current_shop_id());

-- Mêmes colonnes que orders.outbox_events : un seul relais les lit toutes (donc sans Row-Level Security).
CREATE TABLE shop.outbox_events (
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

COMMENT ON TABLE shop.outbox_events IS 'Événements des boutiques en attente de publication (patron outbox)';

CREATE INDEX ix_outbox_events_unpublished ON shop.outbox_events (occurred_at) WHERE published_at IS NULL;
