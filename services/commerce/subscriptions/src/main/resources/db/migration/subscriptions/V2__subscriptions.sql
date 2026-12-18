-- Offres, prix, abonnements, échéances et journal. Conventions : docs/donnees.md ; décisions : ADR 0023.

-- Boutique courante de la transaction, posée par l'application : set_config('app.shop_id', …, true).
CREATE FUNCTION subscriptions.current_shop_id() RETURNS uuid
    LANGUAGE sql STABLE AS $$
SELECT nullif(current_setting('app.shop_id', true), '')::uuid
$$;

COMMENT ON FUNCTION subscriptions.current_shop_id() IS
    'Boutique courante (app.shop_id) lue par les politiques Row-Level Security ; NULL si absente';

CREATE FUNCTION subscriptions.refuse_change() RETURNS trigger
    LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'subscriptions.% est en ajout seul : % refusé', TG_TABLE_NAME, TG_OP;
END;
$$;

-- Offres de la plateforme : sans boutique, donc sans Row-Level Security.
CREATE TABLE subscriptions.plans (
    code         text        NOT NULL,
    name         text        NOT NULL,
    max_products integer     NOT NULL,
    max_staff    integer,
    period_months integer    NOT NULL DEFAULT 1,
    active       boolean     NOT NULL DEFAULT true,
    created_at   timestamptz NOT NULL DEFAULT now(),
    updated_at   timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_plans PRIMARY KEY (code),
    CONSTRAINT ck_plans_max_products CHECK (max_products > 0),
    CONSTRAINT ck_plans_max_staff CHECK (max_staff IS NULL OR max_staff >= 0),
    CONSTRAINT ck_plans_period CHECK (period_months > 0)
);

COMMENT ON TABLE subscriptions.plans IS 'Offres de la plateforme, sans Row-Level Security : aucune donnée de boutique';
COMMENT ON COLUMN subscriptions.plans.max_staff IS 'Plafond d''employés ; NULL : pas de plafond (non appliqué pour Essentiel)';

CREATE TRIGGER trg_plans_updated_at
    BEFORE UPDATE ON subscriptions.plans
    FOR EACH ROW EXECUTE FUNCTION subscriptions.set_updated_at();

INSERT INTO subscriptions.plans (code, name, max_products, max_staff, period_months)
VALUES ('ESSENTIEL', 'Essentiel', 200, NULL, 1);

-- Un prix ne se modifie pas : un nouveau prix est une nouvelle ligne datée.
CREATE TABLE subscriptions.plan_prices (
    plan_code  text        NOT NULL,
    currency   char(3)     NOT NULL,
    amount     bigint      NOT NULL,
    valid_from timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_plan_prices PRIMARY KEY (plan_code, currency, valid_from),
    CONSTRAINT fk_plan_prices_plans FOREIGN KEY (plan_code) REFERENCES subscriptions.plans (code),
    CONSTRAINT ck_plan_prices_amount CHECK (amount > 0)
);

COMMENT ON TABLE subscriptions.plan_prices IS
    'Prix des offres par devise, en unités mineures, sans conversion ; en ajout seul';

CREATE TRIGGER trg_plan_prices_append_only
    BEFORE UPDATE OR DELETE ON subscriptions.plan_prices
    FOR EACH ROW EXECUTE FUNCTION subscriptions.refuse_change();

INSERT INTO subscriptions.plan_prices (plan_code, currency, amount, valid_from)
VALUES ('ESSENTIEL', 'XOF', 5000, '2026-01-01T00:00:00Z');

-- Un abonnement par boutique. Sans Row-Level Security, comme catalog.stock_reservations : la tâche planifiée parcourt
-- les abonnements de toutes les boutiques ; la table ne contient ni donnée personnelle ni montant.
CREATE TABLE subscriptions.subscriptions (
    shop_id                 uuid        NOT NULL,
    owner_account_id        uuid        NOT NULL,
    country                 char(2)     NOT NULL,
    plan_code               text        NOT NULL,
    status                  text        NOT NULL,
    trial_granted           boolean     NOT NULL,
    trial_ends_at           timestamptz,
    current_period_start    timestamptz,
    current_period_end      timestamptz,
    grace_ends_at           timestamptz,
    grace_extension_seconds bigint      NOT NULL DEFAULT 0,
    paused_at               timestamptz,
    credit_periods          integer     NOT NULL DEFAULT 0,
    next_action_at          timestamptz,
    version                 bigint      NOT NULL DEFAULT 0,
    created_at              timestamptz NOT NULL DEFAULT now(),
    updated_at              timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_subscriptions PRIMARY KEY (shop_id),
    CONSTRAINT fk_subscriptions_plans FOREIGN KEY (plan_code) REFERENCES subscriptions.plans (code),
    CONSTRAINT ck_subscriptions_country CHECK (country IN ('CI', 'SN', 'ML', 'BF', 'NE', 'CM', 'GN', 'GM', 'SL', 'UG')),
    CONSTRAINT ck_subscriptions_status CHECK (status IN ('TRIALING', 'TRIAL_ENDED', 'ACTIVE', 'PAST_DUE', 'PAUSED', 'CLOSED')),
    CONSTRAINT ck_subscriptions_credit CHECK (credit_periods >= 0),
    CONSTRAINT ck_subscriptions_grace_extension CHECK (grace_extension_seconds >= 0),
    CONSTRAINT ck_subscriptions_period CHECK (status NOT IN ('ACTIVE', 'PAST_DUE') OR current_period_end IS NOT NULL),
    CONSTRAINT ck_subscriptions_grace CHECK (status <> 'PAST_DUE' OR grace_ends_at IS NOT NULL)
);

COMMENT ON TABLE subscriptions.subscriptions IS
    'Abonnement de chaque boutique, hors Row-Level Security : parcouru par la tâche planifiée pour toutes les boutiques';
COMMENT ON COLUMN subscriptions.subscriptions.trial_granted IS
    'Cette boutique a reçu l''essai gratuit : un seul par propriétaire, la boutique suivante commence sans essai';
COMMENT ON COLUMN subscriptions.subscriptions.current_period_end IS
    'Fin de la dernière période payée ; payer d''avance la prolonge';
COMMENT ON COLUMN subscriptions.subscriptions.grace_extension_seconds IS
    'Grâce ajoutée parce que le paiement en ligne était indisponible : une panne ne met jamais une boutique en pause';
COMMENT ON COLUMN subscriptions.subscriptions.credit_periods IS
    'Périodes payées en double, consommées aux échéances suivantes';
COMMENT ON COLUMN subscriptions.subscriptions.next_action_at IS
    'Date du prochain pas de la tâche planifiée (fin d''essai, échéance, fin de grâce) ; NULL : rien à faire';

CREATE INDEX ix_subscriptions_next_action ON subscriptions.subscriptions (next_action_at)
    WHERE next_action_at IS NOT NULL;

-- Une seule période d'essai par propriétaire.
CREATE UNIQUE INDEX uq_subscriptions_owner_trial ON subscriptions.subscriptions (owner_account_id)
    WHERE trial_granted;

CREATE TRIGGER trg_subscriptions_updated_at
    BEFORE UPDATE ON subscriptions.subscriptions
    FOR EACH ROW EXECUTE FUNCTION subscriptions.set_updated_at();

-- Échéances : ce que la boutique doit ou a payé pour une période.
CREATE TABLE subscriptions.charges (
    shop_id             uuid        NOT NULL,
    id                  uuid        NOT NULL,
    plan_code           text        NOT NULL,
    period_start        timestamptz NOT NULL,
    period_end          timestamptz NOT NULL,
    kind                text        NOT NULL,
    method              text        NOT NULL DEFAULT 'ONLINE',
    merchant_amount     bigint      NOT NULL,
    fee_amount          bigint      NOT NULL DEFAULT 0,
    gross_amount        bigint      NOT NULL,
    currency            char(3)     NOT NULL,
    collection_rate_bps integer     NOT NULL DEFAULT 0,
    payout_rate_bps     integer     NOT NULL DEFAULT 0,
    status              text        NOT NULL DEFAULT 'OPEN',
    payment_id          uuid,
    paid_at             timestamptz,
    late                boolean     NOT NULL DEFAULT false,
    note                text,
    version             bigint      NOT NULL DEFAULT 0,
    created_at          timestamptz NOT NULL DEFAULT now(),
    updated_at          timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_charges PRIMARY KEY (shop_id, id),
    CONSTRAINT fk_charges_subscriptions FOREIGN KEY (shop_id) REFERENCES subscriptions.subscriptions (shop_id),
    CONSTRAINT fk_charges_plans FOREIGN KEY (plan_code) REFERENCES subscriptions.plans (code),
    CONSTRAINT ck_charges_kind CHECK (kind IN ('FIRST', 'RENEWAL')),
    CONSTRAINT ck_charges_method CHECK (method IN ('ONLINE', 'MANUAL')),
    CONSTRAINT ck_charges_status CHECK (status IN ('OPEN', 'PAID', 'CANCELLED')),
    CONSTRAINT ck_charges_amounts CHECK (merchant_amount >= 0 AND fee_amount >= 0 AND gross_amount = merchant_amount + fee_amount),
    CONSTRAINT ck_charges_period CHECK (period_end > period_start),
    CONSTRAINT ck_charges_paid CHECK (status <> 'PAID' OR paid_at IS NOT NULL),
    CONSTRAINT ck_charges_note CHECK (note IS NULL OR char_length(note) <= 200)
);

COMMENT ON TABLE subscriptions.charges IS 'Échéances d''abonnement ; method MANUAL : période payée hors ligne, enregistrée par l''équipe';

-- Une seule échéance ouverte par boutique, et une période payée une seule fois.
CREATE UNIQUE INDEX uq_charges_open ON subscriptions.charges (shop_id) WHERE status = 'OPEN';
CREATE UNIQUE INDEX uq_charges_paid_period ON subscriptions.charges (shop_id, period_start) WHERE status = 'PAID';

CREATE TRIGGER trg_charges_updated_at
    BEFORE UPDATE ON subscriptions.charges
    FOR EACH ROW EXECUTE FUNCTION subscriptions.set_updated_at();

ALTER TABLE subscriptions.charges ENABLE ROW LEVEL SECURITY;
ALTER TABLE subscriptions.charges FORCE ROW LEVEL SECURITY;
CREATE POLICY pol_charges_isolation ON subscriptions.charges
    USING (shop_id = subscriptions.current_shop_id()) WITH CHECK (shop_id = subscriptions.current_shop_id());

-- Journal des changements d'état, en ajout seul.
CREATE TABLE subscriptions.subscription_events (
    shop_id     uuid        NOT NULL,
    position    bigint      GENERATED ALWAYS AS IDENTITY,
    type        text        NOT NULL,
    from_status text,
    to_status   text        NOT NULL,
    detail      jsonb       NOT NULL DEFAULT '{}',
    actor       text        NOT NULL,
    at          timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_subscription_events PRIMARY KEY (shop_id, position),
    CONSTRAINT fk_subscription_events_subscriptions FOREIGN KEY (shop_id) REFERENCES subscriptions.subscriptions (shop_id),
    CONSTRAINT ck_subscription_events_detail CHECK (jsonb_typeof(detail) = 'object')
);

COMMENT ON TABLE subscriptions.subscription_events IS
    'Journal des changements d''abonnement, en ajout seul ; actor : SYSTEM ou identifiant du compte de l''équipe';

CREATE TRIGGER trg_subscription_events_append_only
    BEFORE UPDATE OR DELETE ON subscriptions.subscription_events
    FOR EACH ROW EXECUTE FUNCTION subscriptions.refuse_change();

ALTER TABLE subscriptions.subscription_events ENABLE ROW LEVEL SECURITY;
ALTER TABLE subscriptions.subscription_events FORCE ROW LEVEL SECURITY;
CREATE POLICY pol_subscription_events_isolation ON subscriptions.subscription_events
    USING (shop_id = subscriptions.current_shop_id()) WITH CHECK (shop_id = subscriptions.current_shop_id());

-- Reprise des boutiques existantes : essai de 14 jours (valeur de butiki.subscriptions.trial-days par défaut) pour la
-- première boutique de chaque propriétaire, essai déjà terminé pour les suivantes. Le schéma shop est migré avant
-- celui-ci. La Row-Level Security de shop.shops s'applique aussi à Flyway : on lit chaque boutique dans son contexte.
DO $$
DECLARE
    current_shop uuid;
    shop_row     record;
    with_trial   boolean;
    new_status   text;
BEGIN
    FOR current_shop IN SELECT shop_id FROM shop.shop_slugs ORDER BY created_at, shop_id LOOP
        PERFORM set_config('app.shop_id', current_shop::text, true);
        SELECT owner_account_id, country INTO shop_row FROM shop.shops WHERE id = current_shop;
        IF NOT FOUND THEN
            CONTINUE;
        END IF;
        with_trial := NOT EXISTS (
            SELECT 1 FROM subscriptions.subscriptions s
            WHERE s.owner_account_id = shop_row.owner_account_id AND s.trial_granted);
        new_status := CASE WHEN with_trial THEN 'TRIALING' ELSE 'TRIAL_ENDED' END;
        INSERT INTO subscriptions.subscriptions
            (shop_id, owner_account_id, country, plan_code, status, trial_granted, trial_ends_at, next_action_at)
        VALUES (
            current_shop, shop_row.owner_account_id, shop_row.country, 'ESSENTIEL', new_status, with_trial,
            CASE WHEN with_trial THEN now() + interval '14 days' ELSE now() END,
            CASE WHEN with_trial THEN now() + interval '14 days' END);
        INSERT INTO subscriptions.subscription_events (shop_id, type, from_status, to_status, actor)
        VALUES (current_shop,
                CASE WHEN with_trial THEN 'TRIAL_STARTED' ELSE 'CREATED_WITHOUT_TRIAL' END,
                NULL, new_status, 'SYSTEM');
    END LOOP;
    PERFORM set_config('app.shop_id', '', true);
END;
$$;
