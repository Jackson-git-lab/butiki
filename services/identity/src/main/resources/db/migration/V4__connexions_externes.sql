-- Comptes ouverts chez un fournisseur d'identité (Google) et rattachés à un compte Butiki.
-- Conventions : docs/donnees.md

-- Le fournisseur identifie la personne par « subject » (claim sub), stable même si elle change d'adresse e-mail :
-- c'est lui qu'on retient, pas l'e-mail. Un compte Butiki peut avoir plusieurs connexions externes.
CREATE TABLE identity.external_logins (
    provider   text        NOT NULL,
    subject    text        NOT NULL,
    account_id uuid        NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_external_logins PRIMARY KEY (provider, subject),
    CONSTRAINT fk_external_logins_account FOREIGN KEY (account_id)
        REFERENCES identity.accounts (id) ON DELETE CASCADE,
    CONSTRAINT ck_external_logins_provider CHECK (provider IN ('GOOGLE'))
);

-- Un compte Butiki a au plus un compte Google.
CREATE UNIQUE INDEX uq_external_logins_account_provider ON identity.external_logins (account_id, provider);

COMMENT ON TABLE identity.external_logins IS 'Comptes Google (sub) rattachés à un compte Butiki';
