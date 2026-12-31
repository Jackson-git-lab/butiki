-- Numéros qu'une boutique refuse : une commande passée avec l'un d'eux n'est pas enregistrée. Donnée personnelle :
-- effacée avec le client, avec le compte de la personne et à la fermeture de la boutique.

CREATE TABLE orders.blocked_phones (
    shop_id     uuid        NOT NULL,
    id          uuid        NOT NULL,
    phone       text        NOT NULL,
    created_at  timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_blocked_phones PRIMARY KEY (shop_id, id),
    CONSTRAINT uq_blocked_phones_shop_id_phone UNIQUE (shop_id, phone),
    CONSTRAINT ck_blocked_phones_phone CHECK (phone ~ '^\+[1-9][0-9]{7,14}$')
);

COMMENT ON TABLE orders.blocked_phones IS
    'Numéros dont la boutique refuse les commandes ; l''acheteur n''en est pas informé';
COMMENT ON COLUMN orders.blocked_phones.phone IS 'Format international (E.164)';

CREATE INDEX ix_blocked_phones_phone ON orders.blocked_phones (phone);

ALTER TABLE orders.blocked_phones ENABLE ROW LEVEL SECURITY;
ALTER TABLE orders.blocked_phones FORCE ROW LEVEL SECURITY;
CREATE POLICY pol_blocked_phones_isolation ON orders.blocked_phones
    USING (shop_id = orders.current_shop_id()) WITH CHECK (shop_id = orders.current_shop_id());

-- Export et suppression du compte d'une personne : retrouver son numéro dans toutes les boutiques, en lecture seule.
CREATE POLICY pol_blocked_phones_subject_read ON orders.blocked_phones
    FOR SELECT
    USING (phone = orders.subject_phone());
