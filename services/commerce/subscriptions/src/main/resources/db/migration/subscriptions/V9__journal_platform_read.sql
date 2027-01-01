-- Journal de l'administration : les périodes saisies à la main par l'équipe se lisent dans toutes les boutiques, en
-- lecture seule.

CREATE FUNCTION subscriptions.platform_read() RETURNS boolean
    LANGUAGE sql STABLE AS $$
SELECT coalesce(current_setting('app.platform_read', true), '') = 'on'
$$;

COMMENT ON FUNCTION subscriptions.platform_read() IS
    'Vrai quand la transaction a demandé la lecture de toutes les boutiques (administration de la plateforme)';

CREATE POLICY pol_subscription_events_platform_read ON subscriptions.subscription_events
    FOR SELECT
    USING (subscriptions.platform_read());
