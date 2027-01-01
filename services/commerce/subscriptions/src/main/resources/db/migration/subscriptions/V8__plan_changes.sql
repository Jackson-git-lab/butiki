-- Journal des changements d'offres et de prix faits par l'équipe. Sans boutique, donc sans Row-Level Security.
-- Conventions : docs/donnees.md ; décisions : ADR 0023.
CREATE TABLE subscriptions.plan_changes (
    id               uuid        NOT NULL,
    plan_code        text        NOT NULL,
    action           text        NOT NULL,
    before           jsonb,
    after            jsonb       NOT NULL,
    reason           text        NOT NULL,
    actor_account_id uuid        NOT NULL,
    created_at       timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_plan_changes PRIMARY KEY (id),
    CONSTRAINT fk_plan_changes_plans FOREIGN KEY (plan_code) REFERENCES subscriptions.plans (code),
    CONSTRAINT ck_plan_changes_action CHECK (action IN ('PRICE_ADDED', 'ACTIVATED', 'DEACTIVATED')),
    CONSTRAINT ck_plan_changes_before CHECK (before IS NULL OR jsonb_typeof(before) = 'object'),
    CONSTRAINT ck_plan_changes_after CHECK (jsonb_typeof(after) = 'object'),
    CONSTRAINT ck_plan_changes_reason CHECK (char_length(reason) BETWEEN 3 AND 500)
);

COMMENT ON TABLE subscriptions.plan_changes IS
    'Changements d''offres et de prix par l''équipe, en ajout seul ; actor_account_id : compte de l''équipe';

CREATE INDEX ix_plan_changes_plan ON subscriptions.plan_changes (plan_code, created_at);

CREATE TRIGGER trg_plan_changes_append_only
    BEFORE UPDATE OR DELETE ON subscriptions.plan_changes
    FOR EACH ROW EXECUTE FUNCTION subscriptions.refuse_change();
