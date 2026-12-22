-- Signaux de fraude : observations, signaux déclenchés, dossiers et décisions.
-- Aucun numéro, nom ou adresse IP en clair : seulement des empreintes HMAC (clé PAYMENTS_HASH_KEY, ou RISK_IP_KEY pour
-- l'adresse, calculée par Commerce). Comme le reste de Paiements, pas de Row-Level Security : shop_id en tête des clés ;
-- les index de recherche par numéro, adresse ou payeur couvrent toutes les boutiques, c'est leur objet.

CREATE TABLE payments.risk_observations (
    shop_id        uuid        NOT NULL,
    id             uuid        NOT NULL,
    kind           text        NOT NULL,
    order_id       uuid        NOT NULL,
    payment_id     uuid,
    phone_hash     text,
    ip_hash        text,
    name_hash      text,
    payer_hash     text,
    payment_method text,
    reason         text,
    amount         bigint,
    currency       char(3),
    occurred_at    timestamptz NOT NULL,
    CONSTRAINT pk_risk_observations PRIMARY KEY (shop_id, id),
    CONSTRAINT ck_risk_observations_kind CHECK (kind IN
        ('ORDER_CREATED', 'ORDER_CANCELLED', 'ORDER_REFUNDED', 'PAYMENT_FAILED', 'PAYMENT_CONFIRMED'))
);

CREATE INDEX ix_risk_observations_phone ON payments.risk_observations (phone_hash, occurred_at)
    WHERE phone_hash IS NOT NULL;
CREATE INDEX ix_risk_observations_ip ON payments.risk_observations (ip_hash, occurred_at)
    WHERE ip_hash IS NOT NULL;
CREATE INDEX ix_risk_observations_payer ON payments.risk_observations (payer_hash, occurred_at)
    WHERE payer_hash IS NOT NULL;
CREATE INDEX ix_risk_observations_shop ON payments.risk_observations (shop_id, occurred_at);
CREATE INDEX ix_risk_observations_order ON payments.risk_observations (shop_id, order_id, kind);

COMMENT ON TABLE payments.risk_observations IS
    'Un fait vu dans les événements de commande et de paiement, sans donnée personnelle en clair ; conservé 90 jours';

CREATE TABLE payments.risk_signals (
    shop_id      uuid        NOT NULL,
    id           uuid        NOT NULL,
    subject_type text        NOT NULL,
    subject_id   uuid        NOT NULL,
    rule         text        NOT NULL,
    points       integer     NOT NULL,
    details      jsonb       NOT NULL,
    triggered_at timestamptz NOT NULL,
    created_at   timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_risk_signals PRIMARY KEY (shop_id, id),
    -- Une règle ne compte qu'une fois par sujet : rejouer un événement ne change rien.
    CONSTRAINT uq_risk_signals_subject_rule UNIQUE (shop_id, subject_id, rule),
    CONSTRAINT ck_risk_signals_subject CHECK (subject_type IN ('ORDER', 'SHOP')),
    CONSTRAINT ck_risk_signals_points CHECK (points > 0)
);

CREATE INDEX ix_risk_signals_triggered_at ON payments.risk_signals (triggered_at);

COMMENT ON TABLE payments.risk_signals IS 'Règle déclenchée pour une commande ou une boutique ; conservé 1 an';
COMMENT ON COLUMN payments.risk_signals.details IS 'Compteurs et seuils seulement, jamais d''identifiant de personne';

CREATE TABLE payments.risk_cases (
    shop_id      uuid        NOT NULL,
    id           uuid        NOT NULL,
    subject_type text        NOT NULL,
    subject_id   uuid        NOT NULL,
    score        integer     NOT NULL,
    level        text        NOT NULL,
    status       text        NOT NULL DEFAULT 'OPEN',
    shadow       boolean     NOT NULL,
    version      bigint      NOT NULL DEFAULT 0,
    created_at   timestamptz NOT NULL DEFAULT now(),
    updated_at   timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_risk_cases PRIMARY KEY (shop_id, id),
    CONSTRAINT uq_risk_cases_id UNIQUE (id),
    CONSTRAINT uq_risk_cases_subject UNIQUE (shop_id, subject_type, subject_id),
    CONSTRAINT ck_risk_cases_subject CHECK (subject_type IN ('ORDER', 'SHOP')),
    CONSTRAINT ck_risk_cases_level CHECK (level IN ('LOG', 'MERCHANT', 'REVIEW')),
    CONSTRAINT ck_risk_cases_status CHECK (status IN ('OPEN', 'FALSE_POSITIVE', 'CONFIRMED', 'CLOSED'))
);

CREATE INDEX ix_risk_cases_status_updated_at ON payments.risk_cases (status, level, updated_at DESC);

CREATE TRIGGER trg_risk_cases_updated_at
    BEFORE UPDATE ON payments.risk_cases
    FOR EACH ROW EXECUTE FUNCTION payments.set_updated_at();

COMMENT ON TABLE payments.risk_cases IS 'Dossier de risque d''une commande ou d''une boutique ; conservé 3 ans';
COMMENT ON COLUMN payments.risk_cases.shadow IS 'Ouvert en mode observation : aucune alerte ni retenue';

-- Notes et décisions de l'équipe : ajout seul. Aucune clé étrangère, ni vers un compte ni vers le dossier, pour que le
-- journal survive à leur suppression ; il ne contient aucune donnée personnelle (l'adresse de l'auteur est hachée).
CREATE TABLE payments.risk_decisions (
    id            uuid        NOT NULL,
    case_id       uuid        NOT NULL,
    shop_id       uuid        NOT NULL,
    actor_id      uuid        NOT NULL,
    action        text        NOT NULL,
    reason        text        NOT NULL,
    actor_ip_hash bytea,
    created_at    timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_risk_decisions PRIMARY KEY (id),
    CONSTRAINT ck_risk_decisions_action CHECK (action IN ('NOTE', 'FALSE_POSITIVE', 'CONFIRMED'))
);

CREATE INDEX ix_risk_decisions_case ON payments.risk_decisions (case_id, created_at);

CREATE TRIGGER trg_risk_decisions_append_only
    BEFORE UPDATE OR DELETE ON payments.risk_decisions
    FOR EACH ROW EXECUTE FUNCTION payments.refuse_change();

COMMENT ON TABLE payments.risk_decisions IS 'Notes et décisions de l''équipe sur un dossier, en ajout seul, sans purge';

CREATE TABLE payments.risk_shop_stats (
    shop_id          uuid        NOT NULL,
    currency         char(3)     NOT NULL,
    median_amount    bigint      NOT NULL,
    paid_count       integer     NOT NULL,
    p99_daily_amount bigint,
    computed_at      timestamptz NOT NULL,
    CONSTRAINT pk_risk_shop_stats PRIMARY KEY (shop_id, currency)
);

COMMENT ON TABLE payments.risk_shop_stats IS
    'Médiane des commandes payées sur 30 jours et nombre de payées, par boutique ; p99 des volumes quotidiens de la devise ; recalculé chaque nuit';
