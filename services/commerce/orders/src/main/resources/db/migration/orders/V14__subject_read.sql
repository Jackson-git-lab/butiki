-- Export des données personnelles : retrouver, dans toutes les boutiques, les commandes et les fiches d'une personne.
-- En lecture seule, et seulement quand la transaction nomme le sujet (app.subject_account, app.subject_phone,
-- app.subject_email, posés par une seule classe avec le compte et ses contacts vérifiés). Écrire reste réservé à la
-- boutique courante. Conventions : docs/donnees.md

CREATE FUNCTION orders.subject_account() RETURNS uuid
    LANGUAGE sql STABLE AS $$
SELECT nullif(current_setting('app.subject_account', true), '')::uuid
$$;

CREATE FUNCTION orders.subject_phone() RETURNS text
    LANGUAGE sql STABLE AS $$
SELECT nullif(current_setting('app.subject_phone', true), '')
$$;

CREATE FUNCTION orders.subject_email() RETURNS text
    LANGUAGE sql STABLE AS $$
SELECT nullif(current_setting('app.subject_email', true), '')
$$;

COMMENT ON FUNCTION orders.subject_account() IS
    'Compte dont la transaction lit les données (app.subject_account) ; NULL si absent';
COMMENT ON FUNCTION orders.subject_phone() IS 'Téléphone vérifié de ce compte ; NULL si absent';
COMMENT ON FUNCTION orders.subject_email() IS 'E-mail vérifié de ce compte ; NULL si absent';

CREATE POLICY pol_orders_subject_read ON orders.orders
    FOR SELECT
    USING (customer_account_id = orders.subject_account() OR customer_phone = orders.subject_phone());

CREATE POLICY pol_shop_customers_subject_read ON orders.shop_customers
    FOR SELECT
    USING (phone = orders.subject_phone() OR email = orders.subject_email());

-- +99900000000 remplace le téléphone d'un client effacé : il ne désigne personne.
CREATE INDEX ix_orders_customer_account_id ON orders.orders (customer_account_id)
    WHERE customer_account_id IS NOT NULL;
CREATE INDEX ix_orders_customer_phone ON orders.orders (customer_phone) WHERE customer_phone <> '+99900000000';
CREATE INDEX ix_shop_customers_phone ON orders.shop_customers (phone) WHERE phone IS NOT NULL;
CREATE INDEX ix_shop_customers_email ON orders.shop_customers (email) WHERE email IS NOT NULL;
