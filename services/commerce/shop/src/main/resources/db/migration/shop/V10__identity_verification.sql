-- Identité du vendeur : Jèko la vérifie avant d'ouvrir l'encaissement, Butiki n'en garde que le résultat. Aucun nom ni
-- aucune pièce : seulement l'empreinte du nom du vendeur affiché au moment de la vérification.

CREATE TABLE shop.identity_verifications (
    shop_id          uuid        NOT NULL,
    status           text        NOT NULL,
    source           text        NOT NULL DEFAULT 'JEKO',
    seller_name_hash text,
    verified_at      timestamptz,
    withdrawn_at     timestamptz,
    changed_at       timestamptz NOT NULL,
    CONSTRAINT pk_identity_verifications PRIMARY KEY (shop_id),
    CONSTRAINT fk_identity_verifications_shops FOREIGN KEY (shop_id) REFERENCES shop.shops (id) ON DELETE CASCADE,
    CONSTRAINT ck_identity_verifications_status CHECK (status IN ('NONE', 'PENDING', 'READY', 'SUSPENDED')),
    CONSTRAINT ck_identity_verifications_source CHECK (source = 'JEKO')
);

COMMENT ON TABLE shop.identity_verifications IS
    'Résultat de la vérification d''identité du vendeur ; effacé avec les données de la boutique fermée';
COMMENT ON COLUMN shop.identity_verifications.status IS 'Dernier statut du compte de paiement publié par Paiements';
COMMENT ON COLUMN shop.identity_verifications.seller_name_hash IS
    'SHA-256 du nom du vendeur couvert par la vérification ; le badge est masqué si le nom affiché diffère';
COMMENT ON COLUMN shop.identity_verifications.withdrawn_at IS 'Badge retiré par l''équipe ; NULL : non retiré';
COMMENT ON COLUMN shop.identity_verifications.changed_at IS 'Date du dernier statut reçu : départage les messages';

ALTER TABLE shop.identity_verifications ENABLE ROW LEVEL SECURITY;
ALTER TABLE shop.identity_verifications FORCE ROW LEVEL SECURITY;

CREATE POLICY pol_identity_verifications_isolation ON shop.identity_verifications
    USING (shop_id = shop.current_shop_id())
    WITH CHECK (shop_id = shop.current_shop_id());

CREATE POLICY pol_identity_verifications_platform_read ON shop.identity_verifications
    FOR SELECT
    USING (shop.platform_read());

-- Journal en ajout seul, sans clé étrangère : statuts reçus et décisions de l'équipe.
CREATE TABLE shop.identity_verification_log (
    id               uuid        NOT NULL,
    shop_id          uuid        NOT NULL,
    action           text        NOT NULL,
    previous_status  text,
    new_status       text        NOT NULL,
    reason           text,
    actor_account_id uuid,
    created_at       timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_identity_verification_log PRIMARY KEY (id),
    CONSTRAINT ck_identity_verification_log_action
        CHECK (action IN ('JEKO_STATUS', 'NAME_CONFIRMED', 'BADGE_WITHDRAWN')),
    CONSTRAINT ck_identity_verification_log_reason CHECK (reason IS NULL OR char_length(reason) BETWEEN 3 AND 500),
    CONSTRAINT ck_identity_verification_log_team
        CHECK (action = 'JEKO_STATUS' OR (reason IS NOT NULL AND actor_account_id IS NOT NULL))
);

COMMENT ON TABLE shop.identity_verification_log IS
    'Vérification du vendeur en ajout seul ; aucun nom, auteur : identifiant interne';

CREATE INDEX ix_identity_verification_log_shop ON shop.identity_verification_log (shop_id, created_at DESC);

CREATE TRIGGER trg_identity_verification_log_append_only
    BEFORE UPDATE OR DELETE ON shop.identity_verification_log
    FOR EACH ROW EXECUTE FUNCTION shop.refuse_change();

ALTER TABLE shop.identity_verification_log ENABLE ROW LEVEL SECURITY;
ALTER TABLE shop.identity_verification_log FORCE ROW LEVEL SECURITY;

CREATE POLICY pol_identity_verification_log_isolation ON shop.identity_verification_log
    USING (shop_id = shop.current_shop_id())
    WITH CHECK (shop_id = shop.current_shop_id());
