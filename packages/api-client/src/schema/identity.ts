// Généré depuis contracts/openapi/identity.json par `pnpm api:generate`. Ne pas modifier à la main.

export interface paths {
    "/admin/accounts/audit": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Journal d'Identité
         * @description ADMIN seulement. Changements de rôle de plateforme et recherches de comptes. Pour la suite, before et beforeId reprennent la date et l'identifiant de la dernière ligne reçue.
         */
        get: operations["readAccountsAudit"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/admin/accounts/search": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        /**
         * Chercher un compte par son adresse e-mail
         * @description ADMIN seulement, avec une authentification de moins de 10 minutes. Adresse exacte, jamais un début d'adresse. Un POST pour qu'elle ne figure dans aucune adresse ni journal d'accès. Chaque recherche est journalisée, trouvée ou non ; 20 par heure et par administrateur.
         */
        post: operations["searchAccount"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/admin/accounts/{id}/platform-role": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        /**
         * Changer le rôle de plateforme d'un compte
         * @description ADMIN seulement, avec une authentification de moins de 10 minutes. Jamais sur son propre compte, jamais en retirant le dernier ADMIN, avec un motif de 3 à 500 caractères. Chaque changement est journalisé (qui, quel compte, ancien et nouveau rôle, motif, empreinte de l'adresse). Les jetons déjà émis gardent leur ancien rôle au plus 5 minutes.
         */
        put: operations["change"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/me/phone": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        /**
         * Envoyer un code au numéro à ajouter
         * @description Mêmes limites que /auth/otp. Authentification de moins de 10 minutes.
         */
        post: operations["requestPhoneCode"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/me/phone/verify": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        /**
         * Vérifier le code et lier le numéro au compte
         * @description 409 phone.taken si le numéro appartient déjà à un autre compte. Authentification de moins de 10 minutes. Si le numéro change, les autres sessions sont fermées et le titulaire est prévenu.
         */
        post: operations["verifyPhone"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/auth/refresh": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        /**
         * Renouveler les jetons
         * @description Échange le cookie butiki_refresh contre de nouveaux cookies. Un jeton ne sert qu'une fois : s'il revient plus tard, la session est fermée (session.reused).
         */
        post: operations["refresh"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/auth/otp": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        /**
         * Envoyer un code par SMS
         * @description Même réponse que le numéro ait un compte ou non. 429 avec Retry-After si trop de demandes.
         */
        post: operations["request"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/auth/otp/verify": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        /**
         * Vérifier le code
         * @description Crée le compte à la première connexion, ouvre une session et pose les cookies butiki_access et butiki_refresh. 5 codes faux bloquent le numéro 15 minutes, puis de plus en plus longtemps.
         */
        post: operations["verify"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/auth/logout": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        /**
         * Se déconnecter
         * @description Ferme la session de cet appareil et efface les cookies.
         */
        post: operations["logout"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/auth/email": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        /**
         * Envoyer un code par e-mail
         * @description Même réponse que l'adresse ait un compte ou non. Adresses jetables refusées (email.disposable). 429 avec Retry-After si trop de demandes.
         */
        post: operations["request_1"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/auth/email/verify": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        /**
         * Vérifier le code reçu par e-mail
         * @description Crée le compte à la première connexion (adresse vérifiée), ouvre une session et pose les cookies butiki_access et butiki_refresh. 5 codes faux bloquent l'adresse 15 minutes, puis de plus en plus longtemps.
         */
        post: operations["verify_1"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/me": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Compte connecté
         * @description 401 sans jeton valable : le front tente alors /auth/refresh. mfaRequired : la validation en deux étapes est active et cette session doit encore saisir son code (POST /auth/2fa/verify). staff : compte de l'équipe Butiki, même avant l'activation de la validation en deux étapes ; toujours faux tant que mfaRequired est vrai.
         */
        get: operations["me"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/auth/google": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Aller se connecter chez Google
         * @description Redirige vers Google. redirect : page du site où revenir ensuite (chemin commençant par /).
         */
        get: operations["start"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/auth/google/callback": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Retour de Google
         * @description Appelé par Google. Crée ou retrouve le compte, ouvre la session, pose les cookies, puis redirige vers la page demandée au départ.
         */
        get: operations["callback"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/auth/csrf": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Obtenir un jeton CSRF
         * @description Dépose le cookie XSRF-TOKEN s'il manque. Le front recopie sa valeur dans l'en-tête X-XSRF-TOKEN de chaque POST, PUT, PATCH et DELETE.
         */
        get: operations["csrf"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/.well-known/jwks.json": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Clés publiques des jetons (JWKS)
         * @description La passerelle et les services vérifient la signature des jetons avec ces clés.
         */
        get: operations["jwks"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/me/consents": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Consentements marketing du compte
         * @description Rien n'est consenti par défaut.
         */
        get: operations["getConsents"];
        /**
         * Donner ou retirer un consentement
         * @description Les canaux absents ne changent pas. Retirer un consentement est immédiat.
         */
        put: operations["updateConsents"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/auth/2fa/verify": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        /**
         * Saisir le code de validation en deux étapes
         * @description Avec le cookie butiki_refresh et un code de l'application (code) ou de secours (recoveryCode). Élève la session restreinte ouverte par le premier facteur, ou, sur une session déjà complète, remet à jour sa dernière authentification (auth_time). Pose de nouveaux cookies. 5 codes faux bloquent le compte 15 minutes, puis de plus en plus longtemps.
         */
        post: operations["verify_2"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/auth/2fa/setup": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        /**
         * Commencer l'activation
         * @description Renvoie le secret et l'adresse otpauth:// à enregistrer dans l'application d'authentification. Valable 10 minutes ; un nouvel appel remplace le secret non confirmé.
         */
        post: operations["setup"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/auth/2fa/setup/confirm": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        /**
         * Confirmer l'activation avec un premier code
         * @description Renvoie les 10 codes de secours, affichés une seule fois.
         */
        post: operations["confirm"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/auth/2fa/recovery-codes": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        /**
         * Renouveler les codes de secours
         * @description Exige un code de l'application. Les anciens codes cessent de valoir immédiatement.
         */
        post: operations["regenerate"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/auth/2fa/disable": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        /**
         * Désactiver la validation en deux étapes
         * @description Avec un code de l'application (code) ou un code de secours (recoveryCode), pas les deux.
         */
        post: operations["disable"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/auth/2fa": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /** État de la validation en deux étapes du compte */
        get: operations["status"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/auth/methods": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Moyens de connexion ouverts
         * @description phone faux : aucun SMS ne peut partir, les écrans ne proposent pas le téléphone.
         */
        get: operations["methods"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/auth/shop": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        /**
         * Changer de boutique
         * @description Comme /auth/refresh, sur une autre boutique du compte (voir GET /me/shops).
         */
        post: operations["switchShop"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/me/shops": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Mes boutiques
         * @description Celle dont on est propriétaire d'abord. Vide tant que la validation en deux étapes n'est pas saisie. POST /auth/shop passe de l'une à l'autre.
         */
        get: operations["shops"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/me/export": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Exporter les données de mon compte
         * @description Compte, appareils, consentements, boutiques et journal de sécurité. Authentification de moins de 10 minutes, avec le second facteur s'il est activé. 5 exports par jour ; le titulaire est prévenu.
         */
        get: operations["export"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/me/deletion": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * État de ma demande de suppression
         * @description La dernière demande et ses motifs d'attente ou de refus : shop-open, shop-not-purged, orders-in-progress, platform-role. available est faux tant que la suppression n'est pas activée.
         */
        get: operations["deletionState"];
        put?: never;
        /**
         * Demander la suppression de mon compte
         * @description Exécutée après 7 jours, annulable jusque-là ; le titulaire est prévenu à tous ses contacts. Authentification de moins de 10 minutes, avec le second facteur s'il est activé.
         */
        post: operations["requestDeletion"];
        /** Annuler ma demande de suppression */
        delete: operations["cancelDeletion"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/auth/deletion/cancel": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        /** Annuler une suppression avec le lien reçu */
        post: operations["cancelDeletionByLink"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/shops/{shopId}/team": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /** Employés et invitations en attente */
        get: operations["team"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/shops/{shopId}/team/invitations/{invitationId}/resend": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        /**
         * Renvoyer une invitation
         * @description Nouveau lien, l'ancien ne vaut plus rien. Après 60 secondes, 3 fois au plus. Authentification de moins de 10 minutes.
         */
        post: operations["resendInvitation"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/shops/{shopId}/team/invitations/{invitationId}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post?: never;
        /** Annuler une invitation */
        delete: operations["cancelInvitation"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/shops/{shopId}/team/members/{accountId}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post?: never;
        /**
         * Retirer un employé
         * @description Rejouable. Ses sessions restent ouvertes. Authentification de moins de 10 minutes.
         */
        delete: operations["removeMember"];
        options?: never;
        head?: never;
        /**
         * Changer le profil d'un employé
         * @description Authentification de moins de 10 minutes.
         */
        patch: operations["changeMemberProfile"];
        trace?: never;
    };
    "/auth/invitations/preview": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        /**
         * Lire une invitation
         * @description Public, limité par adresse IP. Même réponse pour un lien inconnu, expiré, annulé ou utilisé.
         */
        post: operations["previewInvitation"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/me/invitations/accept": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        /**
         * Accepter une invitation
         * @description Le compte doit avoir vérifié l'adresse ou le numéro invité, et saisi son second facteur s'il est actif. POST /auth/shop passe ensuite sur la boutique.
         */
        post: operations["acceptInvitation"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/me/shops/{shopId}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post?: never;
        /** Quitter une boutique où l'on est employé */
        delete: operations["leaveShop"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/me/sessions": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Appareils connectés
         * @description Sessions ni fermées ni expirées, la dernière utilisée d'abord. Ni ville ni adresse : elles ne sont pas conservées.
         */
        get: operations["listSessions"];
        put?: never;
        post?: never;
        /** Déconnecter tous les autres appareils */
        delete: operations["closeOtherSessions"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/me/sessions/{sessionId}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post?: never;
        /** Déconnecter un appareil */
        delete: operations["closeSession"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
}
export type webhooks = Record<string, never>;
export interface components {
    schemas: {
        AccountSearchRequest: {
            /** @description Adresse exacte et complète */
            email: string;
        };
        AccountSearchResponse: {
            /** @description Vide, ou le seul compte de cette adresse */
            items: components["schemas"]["FoundAccount"][];
        };
        AuditEntry: {
            action: string;
            /** @description Compte auteur */
            actor?: string;
            /** Format: date-time */
            at: string;
            /** Format: uuid */
            id: string;
            /** @description Motif saisi */
            reason?: string;
            /** @description Journal d'origine */
            source: string;
            /** @description Compte visé ; absent si la recherche n'a rien trouvé */
            target?: string;
        };
        AuditPage: {
            hasMore: boolean;
            /** @description Du plus récent au plus ancien */
            items: components["schemas"]["AuditEntry"][];
        };
        FoundAccount: {
            displayName?: string;
            email: string;
            /** Format: uuid */
            id: string;
            /**
             * @description SUPPORT ou ADMIN ; absent sans rôle de plateforme
             * @enum {string}
             */
            role?: "CUSTOMER" | "SHOP_OWNER" | "SHOP_STAFF" | "SUPPORT" | "ADMIN";
            /** @enum {string} */
            status: "ACTIVE" | "SUSPENDED" | "ERASING";
        };
        PlatformRoleRequest: {
            /** @enum {string} */
            role?: "CUSTOMER" | "SHOP_OWNER" | "SHOP_STAFF" | "SUPPORT" | "ADMIN";
            /** @description 3 à 500 caractères, sans donnée personnelle */
            reason: string;
        };
        PlatformRoleResponse: {
            /** Format: uuid */
            accountId?: string;
            /** @enum {string} */
            previousRole?: "CUSTOMER" | "SHOP_OWNER" | "SHOP_STAFF" | "SUPPORT" | "ADMIN";
            /** @enum {string} */
            role?: "CUSTOMER" | "SHOP_OWNER" | "SHOP_STAFF" | "SUPPORT" | "ADMIN";
            changed?: boolean;
        };
        PhoneRequest: {
            phone: string;
        };
        PhoneRequested: {
            /** Format: int64 */
            expiresInSeconds?: number;
            /** Format: int64 */
            resendInSeconds?: number;
        };
        PhoneVerification: {
            phone: string;
            code: string;
        };
        SessionRefreshed: {
            /** Format: uuid */
            accountId?: string;
            /** Format: int64 */
            expiresInSeconds?: number;
        };
        OtpRequest: {
            phone: string;
        };
        OtpRequested: {
            /** Format: int64 */
            expiresInSeconds?: number;
            /** Format: int64 */
            resendInSeconds?: number;
        };
        OtpVerification: {
            phone: string;
            code: string;
            /**
             * @description STOREFRONT : session d'acheteur, sans aucun droit de boutique ni d'équipe
             * @enum {string}
             */
            scope?: "FULL" | "STOREFRONT";
        };
        SignedIn: {
            /** Format: uuid */
            accountId?: string;
            newAccount?: boolean;
            /** Format: int64 */
            expiresInSeconds?: number;
        };
        EmailCodeRequest: {
            email: string;
        };
        EmailCodeRequested: {
            /** Format: int64 */
            expiresInSeconds?: number;
            /** Format: int64 */
            resendInSeconds?: number;
        };
        EmailCodeVerification: {
            email: string;
            code: string;
            /**
             * @description STOREFRONT : session d'acheteur, sans aucun droit de boutique ni d'équipe
             * @enum {string}
             */
            scope?: "FULL" | "STOREFRONT";
        };
        Me: {
            /** Format: uuid */
            accountId?: string;
            displayName?: string;
            email?: string;
            locale?: string;
            mfaEnabled?: boolean;
            mfaRequired?: boolean;
            phone?: string;
            roles?: string[];
            /** Format: uuid */
            shopId?: string;
            shopPermissions?: string[];
            staff?: boolean;
        };
        ChannelState: {
            granted: boolean;
            /**
             * Format: date-time
             * @description Dernier changement ; absent tant que le compte ne s'est jamais prononcé
             */
            changedAt?: string;
        };
        ConsentsResponse: {
            email: components["schemas"]["ChannelState"];
            sms: components["schemas"]["ChannelState"];
        };
        ConsentsRequest: {
            email?: boolean;
            sms?: boolean;
        };
        CodeRequest: {
            code: string;
        };
        DisableRequest: {
            code?: string;
            recoveryCode?: string;
        };
        RecoveryCodesResponse: {
            recoveryCodes?: string[];
        };
        SetupResponse: {
            secret?: string;
            otpauthUri?: string;
            /** Format: int64 */
            expiresInSeconds?: number;
        };
        StatusResponse: {
            enabled?: boolean;
            /** Format: date-time */
            confirmedAt?: string;
            /** Format: int32 */
            recoveryCodesRemaining?: number;
        };
        Verified: {
            /** Format: uuid */
            accountId?: string;
            /** Format: int64 */
            expiresInSeconds?: number;
            /** Format: int32 */
            recoveryCodesRemaining?: number;
        };
        VerifyRequest: {
            code?: string;
            recoveryCode?: string;
        };
        SignInMethods: {
            phone?: boolean;
        };
        MyShop: {
            /** @enum {string} */
            profile?: "SELLER" | "ORDER_PREPARER" | "MANAGER";
            /** @enum {string} */
            role?: "CUSTOMER" | "SHOP_OWNER" | "SHOP_STAFF" | "SUPPORT" | "ADMIN";
            /** Format: uuid */
            shopId?: string;
            shopName?: string;
        };
        ShopChoice: {
            /** Format: uuid */
            shopId?: string;
        };
        AccountExport: {
            /** Format: date-time */
            exportedAt: string;
            account: components["schemas"]["ExportedAccount"];
            twoStepEnabled: boolean;
            externalAccounts: components["schemas"]["ExportedExternalAccount"][];
            sessions: components["schemas"]["ExportedSession"][];
            consents: components["schemas"]["ExportedConsent"][];
            shops: components["schemas"]["ExportedMembership"][];
            securityEvents: components["schemas"]["ExportedSecurityEvent"][];
        };
        ExportedAccount: {
            /** Format: uuid */
            id: string;
            phone?: string;
            phoneVerified: boolean;
            email?: string;
            emailVerified: boolean;
            displayName?: string;
            locale: string;
            platformRole?: string;
            /** Format: date-time */
            createdAt: string;
        };
        ExportedConsent: {
            channel: string;
            granted: boolean;
            /** Format: date-time */
            changedAt: string;
        };
        ExportedExternalAccount: {
            provider: string;
            subject: string;
            /** Format: date-time */
            linkedAt: string;
        };
        ExportedMembership: {
            /** Format: uuid */
            shopId: string;
            role: string;
            staffProfile?: string;
            shopName?: string;
            displayName?: string;
            /** Format: date-time */
            since: string;
        };
        ExportedSecurityEvent: {
            type: string;
            userAgent?: string;
            /** Format: date-time */
            at: string;
        };
        ExportedSession: {
            userAgent?: string;
            signInMethods: string[];
            /** Format: date-time */
            createdAt: string;
            /** Format: date-time */
            lastUsedAt: string;
            /** Format: date-time */
            expiresAt: string;
            /** Format: date-time */
            revokedAt?: string;
        };
        AccountDeletion: {
            available: boolean;
            request?: components["schemas"]["AccountDeletionRequest"];
        };
        AccountDeletionRequest: {
            /** @enum {string} */
            status: "REQUESTED" | "RUNNING" | "BLOCKED" | "COMPLETED" | "CANCELLED";
            /** Format: date-time */
            requestedAt: string;
            /** Format: date-time */
            executeAt: string;
            reasons: string[];
        };
        AccountDeletionScheduled: {
            /** Format: date-time */
            executeAt: string;
        };
        DeletionCancellation: {
            token: string;
        };
        TeamMember: {
            /** Format: uuid */
            accountId: string;
            displayName?: string;
            /** @enum {string} */
            profile?: "SELLER" | "ORDER_PREPARER" | "MANAGER";
            /** Format: date-time */
            since: string;
        };
        TeamInvitation: {
            /** Format: uuid */
            id: string;
            displayName: string;
            /** @enum {string} */
            profile: "SELLER" | "ORDER_PREPARER" | "MANAGER";
            contact: string;
            /** Format: date-time */
            expiresAt: string;
            /** Format: int32 */
            resendsLeft: number;
        };
        Team: {
            members: components["schemas"]["TeamMember"][];
            invitations: components["schemas"]["TeamInvitation"][];
        };
        TeamChange: {
            immediate: boolean;
        };
        ProfileChange: {
            /** @enum {string} */
            profile: "SELLER" | "ORDER_PREPARER" | "MANAGER";
        };
        InvitationToken: {
            token: string;
        };
        InvitationSent: {
            /** Format: uuid */
            invitationId: string;
            link: string;
            /** Format: date-time */
            expiresAt: string;
            emailed: boolean;
        };
        InvitationPreview: {
            shopName: string;
            /** @enum {string} */
            profile: "SELLER" | "ORDER_PREPARER" | "MANAGER";
            contact: string;
            /** Format: date-time */
            expiresAt: string;
        };
        InvitationAccepted: {
            /** Format: uuid */
            shopId: string;
        };
        ConnectedDevice: {
            /** Format: uuid */
            id: string;
            /** @description La session de cette demande */
            current: boolean;
            /** @description En-tête User-Agent à la connexion ; absent s'il n'était pas donné */
            userAgent?: string;
            /** Format: date-time */
            createdAt: string;
            /** Format: date-time */
            lastUsedAt: string;
            methods: string[];
        };
    };
    responses: never;
    parameters: never;
    requestBodies: never;
    headers: never;
    pathItems: never;
}
export type $defs = Record<string, never>;
export interface operations {
    readAccountsAudit: {
        parameters: {
            query?: {
                before?: string;
                beforeId?: string;
                limit?: number;
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description Une page du journal */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["AuditPage"];
                };
            };
            /** @description auth.forbidden */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["AuditPage"];
                };
            };
        };
    };
    searchAccount: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["AccountSearchRequest"];
            };
        };
        responses: {
            /** @description Le compte, s'il existe */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["AccountSearchResponse"];
                };
            };
            /** @description email.invalid */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["AccountSearchResponse"];
                };
            };
            /** @description auth.forbidden, auth.reauthentication-required */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["AccountSearchResponse"];
                };
            };
            /** @description admin.search-limit */
            429: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["AccountSearchResponse"];
                };
            };
        };
    };
    change: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["PlatformRoleRequest"];
            };
        };
        responses: {
            /** @description Le rôle après le changement */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PlatformRoleResponse"];
                };
            };
            /** @description role.invalid, role.reason-invalid */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PlatformRoleResponse"];
                };
            };
            /** @description auth.forbidden, auth.reauthentication-required, admin.self-change */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PlatformRoleResponse"];
                };
            };
            /** @description account.not-found */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PlatformRoleResponse"];
                };
            };
            /** @description admin.last-admin, account.not-active */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PlatformRoleResponse"];
                };
            };
        };
    };
    requestPhoneCode: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["PhoneRequest"];
            };
        };
        responses: {
            /** @description Accepted */
            202: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PhoneRequested"];
                };
            };
            /** @description auth.reauthentication-required ou mfa.required */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    verifyPhone: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["PhoneVerification"];
            };
        };
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description auth.reauthentication-required ou mfa.required */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    refresh: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["SessionRefreshed"];
                };
            };
        };
    };
    request: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["OtpRequest"];
            };
        };
        responses: {
            /** @description Accepted */
            202: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["OtpRequested"];
                };
            };
        };
    };
    verify: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["OtpVerification"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["SignedIn"];
                };
            };
        };
    };
    logout: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    request_1: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["EmailCodeRequest"];
            };
        };
        responses: {
            /** @description Accepted */
            202: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["EmailCodeRequested"];
                };
            };
        };
    };
    verify_1: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["EmailCodeVerification"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["SignedIn"];
                };
            };
        };
    };
    me: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["Me"];
                };
            };
        };
    };
    start: {
        parameters: {
            query?: {
                redirect?: string;
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    callback: {
        parameters: {
            query?: {
                code?: string;
                state?: string;
                error?: string;
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    csrf: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description Cookie XSRF-TOKEN présent */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    jwks: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": {
                        [key: string]: unknown;
                    };
                };
            };
        };
    };
    getConsents: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ConsentsResponse"];
                };
            };
        };
    };
    updateConsents: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["ConsentsRequest"];
            };
        };
        responses: {
            /** @description Aucun canal précisé */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ConsentsResponse"];
                };
            };
        };
    };
    verify_2: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["VerifyRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["Verified"];
                };
            };
            /** @description mfa.invalid-code (remainingAttempts) */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["Verified"];
                };
            };
            /** @description session.missing, session.invalid, session.superseded, session.reused */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["Verified"];
                };
            };
            /** @description mfa.not-enabled */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["Verified"];
                };
            };
            /** @description mfa.locked (Retry-After) */
            429: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["Verified"];
                };
            };
        };
    };
    setup: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["SetupResponse"];
                };
            };
            /** @description auth.reauthentication-required ou mfa.required */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["SetupResponse"];
                };
            };
            /** @description mfa.already-enabled */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["SetupResponse"];
                };
            };
        };
    };
    confirm: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["CodeRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["RecoveryCodesResponse"];
                };
            };
            /** @description mfa.invalid-code (remainingAttempts) */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["RecoveryCodesResponse"];
                };
            };
            /** @description auth.reauthentication-required ou mfa.required */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["RecoveryCodesResponse"];
                };
            };
            /** @description mfa.already-enabled ou mfa.setup-expired */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["RecoveryCodesResponse"];
                };
            };
            /** @description mfa.locked (Retry-After) */
            429: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["RecoveryCodesResponse"];
                };
            };
        };
    };
    regenerate: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["CodeRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["RecoveryCodesResponse"];
                };
            };
            /** @description mfa.invalid-code (remainingAttempts) */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["RecoveryCodesResponse"];
                };
            };
            /** @description auth.reauthentication-required ou mfa.required */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["RecoveryCodesResponse"];
                };
            };
            /** @description mfa.not-enabled */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["RecoveryCodesResponse"];
                };
            };
            /** @description mfa.locked (Retry-After) */
            429: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["RecoveryCodesResponse"];
                };
            };
        };
    };
    disable: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["DisableRequest"];
            };
        };
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description mfa.invalid-code (remainingAttempts) */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description auth.reauthentication-required ou mfa.required */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description mfa.not-enabled */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description mfa.locked (Retry-After) */
            429: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    status: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["StatusResponse"];
                };
            };
        };
    };
    methods: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["SignInMethods"];
                };
            };
        };
    };
    switchShop: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["ShopChoice"];
            };
        };
        responses: {
            /** @description Nouveaux cookies */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["SessionRefreshed"];
                };
            };
            /** @description session.missing, session.invalid ou session.superseded */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["SessionRefreshed"];
                };
            };
            /** @description shop.not-member ou account.suspended */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["SessionRefreshed"];
                };
            };
        };
    };
    shops: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["MyShop"][];
                };
            };
        };
    };
    export: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["AccountExport"];
                };
            };
            /** @description auth.reauthentication-required ou mfa.required */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["AccountExport"];
                };
            };
            /** @description privacy.export-limit (retryAfterSeconds) */
            429: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["AccountExport"];
                };
            };
        };
    };
    deletionState: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["AccountDeletion"];
                };
            };
        };
    };
    requestDeletion: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description Demande enregistrée */
            202: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["AccountDeletionScheduled"];
                };
            };
            /** @description auth.reauthentication-required ou mfa.required */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["AccountDeletionScheduled"];
                };
            };
            /** @description privacy.platform-role ou privacy.already-requested */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["AccountDeletionScheduled"];
                };
            };
            /** @description privacy.deletion-unavailable */
            503: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["AccountDeletionScheduled"];
                };
            };
        };
    };
    cancelDeletion: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description Annulée, ou aucune demande en attente */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description privacy.deletion-started */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    cancelDeletionByLink: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["DeletionCancellation"];
            };
        };
        responses: {
            /** @description Annulée, ou déjà sans effet */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description privacy.unknown-link */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description privacy.deletion-started */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    team: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                shopId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description L'équipe */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["Team"];
                };
            };
        };
    };
    resendInvitation: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                shopId: string;
                invitationId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description Le nouveau lien */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["InvitationSent"];
                };
            };
            /** @description auth.forbidden ou auth.reauthentication-required */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["InvitationSent"];
                };
            };
            /** @description invitation.unknown */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["InvitationSent"];
                };
            };
            /** @description team.resend-too-soon, team.resend-limit ou team.too-many */
            429: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["InvitationSent"];
                };
            };
        };
    };
    cancelInvitation: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                shopId: string;
                invitationId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description Annulée */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description invitation.unknown */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    removeMember: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                shopId: string;
                accountId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description Retiré */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["TeamChange"];
                };
            };
            /** @description auth.forbidden ou auth.reauthentication-required */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["TeamChange"];
                };
            };
            /** @description team.owner */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["TeamChange"];
                };
            };
        };
    };
    changeMemberProfile: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                shopId: string;
                accountId: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["ProfileChange"];
            };
        };
        responses: {
            /** @description Changé */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["TeamChange"];
                };
            };
            /** @description auth.forbidden ou auth.reauthentication-required */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["TeamChange"];
                };
            };
            /** @description team.unknown-member */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["TeamChange"];
                };
            };
            /** @description team.owner */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["TeamChange"];
                };
            };
        };
    };
    previewInvitation: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["InvitationToken"];
            };
        };
        responses: {
            /** @description L'invitation */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["InvitationPreview"];
                };
            };
            /** @description invitation.unknown */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["InvitationPreview"];
                };
            };
            /** @description team.too-many */
            429: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["InvitationPreview"];
                };
            };
        };
    };
    acceptInvitation: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["InvitationToken"];
            };
        };
        responses: {
            /** @description Boutique rejointe */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["InvitationAccepted"];
                };
            };
            /** @description invitation.wrong-account, mfa.required ou account.suspended */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["InvitationAccepted"];
                };
            };
            /** @description invitation.unknown */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["InvitationAccepted"];
                };
            };
            /** @description team.already-member */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["InvitationAccepted"];
                };
            };
            /** @description team.too-many */
            429: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["InvitationAccepted"];
                };
            };
        };
    };
    leaveShop: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                shopId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description Quittée */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["TeamChange"];
                };
            };
            /** @description team.owner */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["TeamChange"];
                };
            };
        };
    };
    listSessions: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ConnectedDevice"][];
                };
            };
            /** @description mfa.required */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ConnectedDevice"][];
                };
            };
        };
    };
    closeOtherSessions: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description Déconnectés */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description mfa.required */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    closeSession: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                sessionId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description Déconnecté */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description mfa.required */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description session.unknown */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description session.current */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
}
