-- Journal de l'administration : l'équipe relit les journaux de toutes les boutiques, en lecture seule. Des politiques
-- ajoutées seulement : la version précédente de l'application continue de fonctionner.

CREATE POLICY pol_moderation_log_platform_read ON shop.moderation_log
    FOR SELECT
    USING (shop.platform_read());

CREATE POLICY pol_closure_log_platform_read ON shop.closure_log
    FOR SELECT
    USING (shop.platform_read());

CREATE POLICY pol_identity_verification_log_platform_read ON shop.identity_verification_log
    FOR SELECT
    USING (shop.platform_read());
