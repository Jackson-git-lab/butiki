-- Comptes et appartenance aux boutiques.
-- Conventions : docs/donnees.md

-- Un compte = une personne. Il se connecte par téléphone (OTP) ou par e-mail ; au moins l'un des deux.
-- Tout compte peut acheter (rôle CUSTOMER implicite). Les rôles de boutique sont dans shop_memberships,
-- les rôles de l'équipe Butiki (SUPPORT, ADMIN) dans platform_role.
CREATE TABLE identity.accounts (
    id                uuid        NOT NULL,
    phone             text,
    phone_verified_at timestamptz,
    email             text,
    email_verified_at timestamptz,
    display_name      text,
    locale            text        NOT NULL DEFAULT 'fr',
    status            text        NOT NULL DEFAULT 'ACTIVE',
    platform_role     text,
    version           bigint      NOT NULL DEFAULT 0,
    created_at        timestamptz NOT NULL DEFAULT now(),
    updated_at        timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_accounts PRIMARY KEY (id),
    CONSTRAINT ck_accounts_contact CHECK (phone IS NOT NULL OR email IS NOT NULL),
    -- E.164 : « + », indicatif sans zéro initial, 15 chiffres au plus
    CONSTRAINT ck_accounts_phone_e164 CHECK (phone ~ '^\+[1-9][0-9]{7,14}$'),
    -- L'application enregistre l'e-mail en minuscules : l'unicité ignore donc la casse.
    CONSTRAINT ck_accounts_email_lowercase CHECK (email = lower(email) AND email LIKE '%_@_%'),
    CONSTRAINT ck_accounts_locale CHECK (locale IN ('fr', 'en')),
    CONSTRAINT ck_accounts_status CHECK (status IN ('ACTIVE', 'SUSPENDED')),
    CONSTRAINT ck_accounts_platform_role CHECK (platform_role IN ('SUPPORT', 'ADMIN')),
    CONSTRAINT uq_accounts_phone UNIQUE (phone),
    CONSTRAINT uq_accounts_email UNIQUE (email)
);

CREATE TRIGGER trg_accounts_updated_at
    BEFORE UPDATE ON identity.accounts
    FOR EACH ROW EXECUTE FUNCTION identity.set_updated_at();

COMMENT ON TABLE identity.accounts IS 'Comptes : acheteurs, commerçants, employés et équipe Butiki';
COMMENT ON COLUMN identity.accounts.platform_role IS 'SUPPORT ou ADMIN pour l''équipe Butiki ; NULL sinon';

-- Appartenance d'un compte à une boutique, avec son rôle dans cette boutique.
-- shop_id désigne une boutique du service Commerce : pas de clé étrangère entre services.
CREATE TABLE identity.shop_memberships (
    shop_id    uuid        NOT NULL,
    account_id uuid        NOT NULL,
    role       text        NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_shop_memberships PRIMARY KEY (shop_id, account_id),
    CONSTRAINT fk_shop_memberships_account FOREIGN KEY (account_id)
        REFERENCES identity.accounts (id) ON DELETE CASCADE,
    CONSTRAINT ck_shop_memberships_role CHECK (role IN ('SHOP_OWNER', 'SHOP_STAFF'))
);

-- À la connexion, on cherche les boutiques d'un compte.
CREATE INDEX ix_shop_memberships_account ON identity.shop_memberships (account_id);

-- Une boutique a un seul propriétaire.
CREATE UNIQUE INDEX uq_shop_memberships_owner
    ON identity.shop_memberships (shop_id)
    WHERE role = 'SHOP_OWNER';

CREATE TRIGGER trg_shop_memberships_updated_at
    BEFORE UPDATE ON identity.shop_memberships
    FOR EACH ROW EXECUTE FUNCTION identity.set_updated_at();

COMMENT ON TABLE identity.shop_memberships IS 'Rôle d''un compte dans une boutique (SHOP_OWNER, SHOP_STAFF)';
