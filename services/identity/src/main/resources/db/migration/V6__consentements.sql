-- Consentements d'un compte aux messages promotionnels, par canal. Chaque changement est daté : on peut
-- prouver quand le consentement a été donné ou retiré. Sans ligne, le consentement n'est pas donné.
-- Conventions : docs/donnees.md

CREATE TABLE identity.account_consents (
    account_id uuid        NOT NULL,
    channel    text        NOT NULL,
    granted    boolean     NOT NULL,
    changed_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_account_consents PRIMARY KEY (account_id, channel),
    CONSTRAINT fk_account_consents_account FOREIGN KEY (account_id)
        REFERENCES identity.accounts (id) ON DELETE CASCADE,
    CONSTRAINT ck_account_consents_channel CHECK (channel IN ('SMS', 'EMAIL'))
);

COMMENT ON TABLE identity.account_consents IS 'Consentement marketing par canal ; changed_at : dernier changement';
