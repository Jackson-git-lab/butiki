// Généré depuis contracts/openapi/payments.json par `pnpm api:generate`. Ne pas modifier à la main.

export interface paths {
    "/admin/payments/audit": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Journal de Paiements
         * @description ADMIN seulement. Notes et décisions sur les dossiers de risque, décisions sur les transferts. Pour la suite, before et beforeId reprennent la date et l'identifiant de la dernière ligne reçue.
         */
        get: operations["readPaymentsAudit"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/webhooks/jeko/{shopId}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        /**
         * Recevoir un webhook de Jèko
         * @description Authentifié par l'en-tête Jeko-Signature.
         */
        post: operations["receive"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/shops/{shopId}/payouts/{payoutId}/retry": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        /**
         * Relancer un reversement bloqué
         * @description Une fois la cause corrigée. L'envoi suit dans les secondes, vers le contact Wave enregistré de la boutique.
         */
        post: operations["retry"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/shops/{shopId}/payment-account": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Lire son compte de paiement
         * @description Réservé au propriétaire de la boutique.
         */
        get: operations["get"];
        put?: never;
        /**
         * Activer le paiement en ligne
         * @description Inscrit le commerçant chez Jèko et renvoie la page de vérification d'identité à ouvrir. Les données d'identité sont transmises à Jèko sans être gardées. Peut être rejoué après une panne.
         */
        post: operations["open"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/shops/{shopId}/payment-account/number-code": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        /**
         * Envoyer un code pour remplacer le numéro Wave avant l'activation
         * @description Le code part au nouveau numéro, puis accompagne le formulaire dans payoutNumberCode. Exige une connexion de moins de 10 minutes.
         */
        post: operations["sendNumberCode"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/shops/{shopId}/payment-account/compliance": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        /**
         * Obtenir un lien de vérification
         * @description Après une vérification refusée ou abandonnée, ou une inscription interrompue.
         */
        post: operations["verify"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/payments/public/{paymentToken}/attempts": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        /**
         * Réessayer de payer
         * @description Après un échec, avant la fin du délai. Un essai déjà ouvert est renvoyé tel quel.
         */
        post: operations["attempt"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/shops/{shopId}/payouts": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Lister ses reversements
         * @description Les 100 derniers, du plus récent au plus ancien.
         */
        get: operations["list"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/shops/{shopId}/payment-account/options": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Listes du formulaire d'inscription
         * @description Villes, communes et activités.
         */
        get: operations["options"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/payments/public/{paymentToken}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Suivre le paiement d'une commande
         * @description État du dernier essai. Juste après la commande, la réponse peut être 404 le temps que la demande soit enregistrée. Un jeton faux et une commande inconnue reçoivent la même réponse.
         */
        get: operations["status"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/shops/{shopId}/refunds": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Lister ses remboursements
         * @description Les 100 derniers, du plus récent au plus ancien.
         */
        get: operations["list_1"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/shops/{shopId}/refunds/{refundId}/retry": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        /**
         * Relancer un remboursement bloqué
         * @description Une fois la cause corrigée (compte prêt, solde suffisant). L'envoi suit dans les secondes, vers le numéro du payeur seulement.
         */
        post: operations["retry_1"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/admin/risk/cases": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Lister les dossiers de risque
         * @description SUPPORT ou ADMIN. Du plus récemment modifié au plus ancien ; filtres facultatifs par statut (OPEN, FALSE_POSITIVE, CONFIRMED, CLOSED) et par palier (LOG, MERCHANT, REVIEW).
         */
        get: operations["list_risk_cases"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/admin/risk/cases/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Voir un dossier
         * @description SUPPORT ou ADMIN. Les règles déclenchées avec leurs compteurs, les notes et les décisions.
         */
        get: operations["get_risk_case"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/admin/risk/cases/{id}/notes": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        /**
         * Ajouter une note
         * @description ADMIN seulement. Une note ne se modifie ni ne se supprime. Pas de donnée personnelle dans le texte (3 à 500 caractères).
         */
        post: operations["note_risk_case"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/admin/risk/cases/{id}/decision": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        /**
         * Décider d'un dossier ouvert
         * @description ADMIN seulement, avec une authentification de moins de 10 minutes. FALSE_POSITIVE ou CONFIRMED, avec un motif, pour trancher un dossier ouvert ; RELEASE_HOLD ou EXTEND_HOLD (extendHours facultatif) pour lever ou prolonger la retenue des reversements de la boutique, tant qu'elle court. Chaque décision écrit une ligne du journal en ajout seul (qui, quoi, motif, empreinte de l'adresse). Trancher un dossier ne retient ni ne libère aucun reversement.
         */
        post: operations["decide_risk_case"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/admin/payments/summary": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Voir ce qui attend l'équipe
         * @description SUPPORT ou ADMIN. Compté au moment de l'appel : transferts bloqués par cause ou sans résultat, montants divergents, paiements ni reversés ni remboursés.
         */
        get: operations["summary"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/admin/payments/transactions": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Lister les paiements
         * @description SUPPORT ou ADMIN. Du plus récent au plus ancien, from inclus et to exclu. Sans shopId ni orderNumber, les 30 derniers jours, 90 au plus ; les montants divergents (status AMOUNT_MISMATCH) sont listés quelle que soit leur date.
         */
        get: operations["transactions"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/admin/payments/shops/{shopId}/transactions/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Voir un paiement
         * @description SUPPORT ou ADMIN. Le paiement, son journal, son reversement avec ses essais et son remboursement. Le numéro du payeur est masqué.
         */
        get: operations["transaction"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/admin/payments/payouts": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Lister les reversements
         * @description SUPPORT ou ADMIN. Du plus récent au plus ancien.
         */
        get: operations["payouts"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/admin/payments/accounts": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Lister les comptes de paiement
         * @description SUPPORT ou ADMIN. Du plus récemment changé au plus ancien, avec le statut de la vérification chez Jèko. Aucune donnée d'identité.
         */
        get: operations["accounts"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/admin/payments/refunds": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Lister les remboursements
         * @description SUPPORT ou ADMIN. Du plus récent au plus ancien.
         */
        get: operations["refunds"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/admin/payments/platform-payouts": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Lister les virements vers Butiki
         * @description SUPPORT ou ADMIN. Du plus récent au plus ancien.
         */
        get: operations["platformPayouts"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/admin/payments/shops/{shopId}/refunds/{refundId}/review": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        /**
         * Vérifier un remboursement au sort incertain
         * @description ADMIN seulement, avec une authentification de moins de 10 minutes. CHECK relit Jèko, au besoin avec l'identifiant du transfert, et applique sa réponse. NOT_SENT clôt un essai de plus de 24 h que Jèko ne connaît pas : le propriétaire peut alors relancer. Aucune décision n'envoie d'argent ; chacune est gardée dans un journal en ajout seul.
         */
        post: operations["reviewRefund"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/admin/payments/shops/{shopId}/payouts/{payoutId}/review": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        /**
         * Vérifier un reversement au sort incertain
         * @description ADMIN seulement, avec une authentification de moins de 10 minutes. CHECK relit Jèko, au besoin avec l'identifiant du transfert, et applique sa réponse. NOT_SENT clôt un essai de plus de 24 h que Jèko ne connaît pas : le propriétaire peut alors relancer. Aucune décision n'envoie d'argent ; chacune est gardée dans un journal en ajout seul.
         */
        post: operations["reviewPayout"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/admin/payments/platform-payouts/{payoutId}/review": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        /**
         * Vérifier un virement vers Butiki au sort incertain
         * @description ADMIN seulement, avec une authentification de moins de 10 minutes. CHECK relit Jèko, au besoin avec l'identifiant du transfert, et applique sa réponse. NOT_SENT clôt un essai de plus de 24 h que Jèko ne connaît pas : il peut alors être relancé. Aucune décision n'envoie d'argent ; chacune est gardée dans un journal en ajout seul.
         */
        post: operations["reviewPlatformPayout"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/admin/payments/platform-payouts/{payoutId}/retry": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        /**
         * Relancer un virement vers Butiki bloqué
         * @description ADMIN seulement, avec une authentification de moins de 10 minutes, une fois la cause corrigée. L'argent ne part que vers le contact Wave configuré de Butiki ; la retenue après un changement de numéro reste appliquée.
         */
        post: operations["retryPlatformPayout"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/payments/mine/export": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Exporter les comptes de paiement de mes boutiques
         * @description Comptes des boutiques possédées, numéros masqués. Authentification de moins de 10 minutes, avec le second facteur s'il est activé ; 5 exports par jour.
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
}
export type webhooks = Record<string, never>;
export interface components {
    schemas: {
        AuditEntry: {
            action: string;
            /** @description Compte auteur ; absent si l'action vient du système */
            actor?: string;
            /** Format: date-time */
            at: string;
            /** Format: uuid */
            id: string;
            /** @description Motif saisi */
            reason?: string;
            /** Format: uuid */
            shopId?: string;
            /** @description Journal d'origine */
            source: string;
            /** @description Dossier ou transfert visé */
            target?: string;
        };
        AuditPage: {
            hasMore: boolean;
            /** @description Du plus récent au plus ancien */
            items: components["schemas"]["AuditEntry"][];
        };
        PayoutResponse: {
            /** Format: uuid */
            id: string;
            /** Format: uuid */
            orderId: string;
            orderNumber: string;
            /** Format: int64 */
            amount: number;
            currency: string;
            /** @enum {string} */
            status: "PENDING" | "SUBMITTING" | "SUBMITTED" | "UNKNOWN" | "PAID_OUT" | "BLOCKED" | "HOLD" | "CANCELLED";
            /**
             * @description Cause, quand le statut est BLOCKED
             * @enum {string|null}
             */
            blockedReason?: "ACCOUNT_NOT_READY" | "COMPLIANCE_REQUIRED" | "INSUFFICIENT_BALANCE" | "TRANSFER_REFUSED" | "FAILED_TOO_OFTEN" | "REVIEW_REQUIRED" | null;
            /** Format: date-time */
            createdAt: string;
            /** Format: date-time */
            paidAt?: string | null;
        };
        Activity: {
            name?: string;
            category?: string;
            categoryActivity?: string;
            address?: string;
            city?: string;
            municipality?: string;
            /** Format: int64 */
            estimatedRevenueLow?: number;
            /** Format: int64 */
            estimatedRevenueHigh?: number;
        };
        Owner: {
            phone?: string;
            firstName?: string;
            lastName?: string;
            sex?: string;
            birthDate?: string;
            birthPlace?: string;
            nationality?: string;
            countryOfResidence?: string;
            city?: string;
            municipality?: string;
            address?: string;
        };
        PaymentAccountRequest: {
            payoutNumber?: string;
            payoutNumberCode?: string;
            owner?: components["schemas"]["Owner"];
            business?: components["schemas"]["Activity"];
        };
        PaymentAccountResponse: {
            /** @enum {string} */
            status: "NOT_STARTED" | "DRAFT" | "ONBOARDED" | "KYC_PENDING" | "KYC_SUBMITTED" | "KYC_FAILED" | "READY" | "SUSPENDED" | "CLOSED";
            payoutNumberMasked?: string;
            /** Format: uri */
            complianceUrl?: string;
        };
        PaymentStatusResponse: {
            /** @enum {string} */
            status: "CREATED" | "REQUESTED" | "SUCCEEDED" | "FAILED" | "EXPIRED" | "REQUEST_FAILED" | "AMOUNT_MISMATCH" | "ABANDONED";
            /** Format: uri */
            redirectUrl?: string;
            /** Format: date-time */
            expiresAt: string;
            /** Format: int64 */
            grossAmount: number;
            /** Format: int64 */
            feeAmount: number;
            currency: string;
            retryable: boolean;
        };
        ActivityCategory: {
            id?: string;
            name?: string;
            activities?: components["schemas"]["Item"][];
        };
        City: {
            id?: string;
            name?: string;
            municipalities?: components["schemas"]["Item"][];
        };
        Item: {
            id?: string;
            name?: string;
        };
        PaymentAccountOptions: {
            cities?: components["schemas"]["City"][];
            categories?: components["schemas"]["ActivityCategory"][];
        };
        RefundResponse: {
            /** Format: uuid */
            id: string;
            /** Format: uuid */
            orderId: string;
            orderNumber: string;
            /** Format: int64 */
            amount: number;
            currency: string;
            /** @enum {string} */
            mode: "TRANSFER_FROM_STORE" | "DECLARED_BY_MERCHANT";
            /** @enum {string} */
            status: "PENDING" | "SUBMITTING" | "SUBMITTED" | "UNKNOWN" | "COMPLETED" | "BLOCKED" | "DECLARED";
            /**
             * @description Cause, quand le statut est BLOCKED
             * @enum {string|null}
             */
            blockedReason?: "PAYER_NUMBER_UNAVAILABLE" | "PAYOUT_ALREADY_SENT" | "ACCOUNT_NOT_READY" | "INSUFFICIENT_BALANCE" | "TRANSFER_REFUSED" | "FAILED_TOO_OFTEN" | "REVIEW_REQUIRED" | null;
            /**
             * Format: date
             * @description Jour déclaré, pour DECLARED_BY_MERCHANT
             */
            declaredOn?: string | null;
            /** Format: date-time */
            createdAt: string;
            /** Format: date-time */
            completedAt?: string | null;
        };
        RiskSummary: {
            /** Format: uuid */
            id?: string;
            /** Format: uuid */
            shopId?: string;
            /** @enum {string} */
            subjectType?: "ORDER" | "SHOP";
            /** Format: uuid */
            subjectId?: string;
            /** Format: int32 */
            score?: number;
            /** @enum {string} */
            level?: "LOG" | "MERCHANT" | "REVIEW";
            /** @enum {string} */
            status?: "OPEN" | "FALSE_POSITIVE" | "CONFIRMED" | "CLOSED";
            shadow?: boolean;
            wouldHold?: boolean;
            /** Format: date-time */
            holdUntil?: string;
            /** Format: date-time */
            createdAt?: string;
            /** Format: date-time */
            updatedAt?: string;
        };
        RiskSignal: {
            rule?: string;
            /** Format: int32 */
            points?: number;
            details?: {
                [key: string]: unknown;
            };
            /** Format: date-time */
            triggeredAt?: string;
        };
        RiskDecisionEntry: {
            /** Format: uuid */
            id?: string;
            /** Format: uuid */
            actorId?: string;
            /** @enum {string} */
            action?: "NOTE" | "FALSE_POSITIVE" | "CONFIRMED" | "HOLD_PLACED" | "HOLD_RELEASED" | "HOLD_EXTENDED";
            reason?: string;
            /** Format: date-time */
            createdAt?: string;
        };
        RiskCaseDetail: {
            summary?: components["schemas"]["RiskSummary"];
            signals?: components["schemas"]["RiskSignal"][];
            decisions?: components["schemas"]["RiskDecisionEntry"][];
            /** Format: date-time */
            shopHoldUntil?: string;
        };
        RiskNoteRequest: {
            text?: string;
        };
        RiskDecisionRequest: {
            /** @enum {string} */
            decision?: "FALSE_POSITIVE" | "CONFIRMED" | "RELEASE_HOLD" | "EXTEND_HOLD";
            reason?: string;
            /** Format: int32 */
            extendHours?: number;
        };
        AdminJournalEntry: {
            /** Format: date-time */
            at: string;
            detail: {
                [key: string]: unknown;
            };
            type: string;
        };
        AdminPayment: {
            /** Format: date-time */
            deadlineAt: string;
            failureReason?: string | null;
            /** Format: int64 */
            feeAmount: number;
            /** Format: date-time */
            lastCheckedAt?: string | null;
            late: boolean;
            payerNumberMasked?: string | null;
            platformCountry?: string | null;
            /** Format: int64 */
            providerFeeAmount?: number | null;
            providerRequestId?: string | null;
            providerTransactionId?: string | null;
            /** Format: date-time */
            requestedAt?: string | null;
            transaction: components["schemas"]["AdminTransaction"];
        };
        AdminPayout: {
            /** Format: int64 */
            amount: number;
            /** Format: int32 */
            attemptCount: number;
            /** @enum {string|null} */
            blockedReason?: "ACCOUNT_NOT_READY" | "COMPLIANCE_REQUIRED" | "INSUFFICIENT_BALANCE" | "TRANSFER_REFUSED" | "FAILED_TOO_OFTEN" | "REVIEW_REQUIRED" | null;
            /** Format: date-time */
            createdAt: string;
            currency: string;
            /** Format: uuid */
            id: string;
            orderNumber: string;
            /** Format: date-time */
            paidAt?: string | null;
            /** Format: uuid */
            paymentId: string;
            providerTransferId?: string | null;
            /** @description Référence du dernier essai */
            reference?: string | null;
            /** Format: uuid */
            shopId: string;
            shopName?: string | null;
            /** @enum {string} */
            status: "PENDING" | "SUBMITTING" | "SUBMITTED" | "UNKNOWN" | "PAID_OUT" | "BLOCKED" | "HOLD" | "CANCELLED";
        };
        AdminPayoutDetail: {
            attempts: components["schemas"]["AdminTransferAttempt"][];
            payout: components["schemas"]["AdminPayout"];
        };
        AdminPayoutPage: {
            hasMore: boolean;
            items: components["schemas"]["AdminPayout"][];
            /** Format: int32 */
            limit: number;
            /** Format: int32 */
            offset: number;
        };
        AdminPlatformPayout: {
            /** Format: int64 */
            amount: number;
            /** Format: int32 */
            attemptCount: number;
            /** @enum {string|null} */
            blockedReason?: "COMPLIANCE_REQUIRED" | "INSUFFICIENT_BALANCE" | "TRANSFER_REFUSED" | "FAILED_TOO_OFTEN" | "REVIEW_REQUIRED" | null;
            /** Format: date */
            businessDay: string;
            /** Format: int32 */
            chunk: number;
            country: string;
            /** Format: date-time */
            createdAt: string;
            currency: string;
            /** Format: uuid */
            id: string;
            /** Format: date-time */
            paidAt?: string | null;
            providerTransferId?: string | null;
            /** @description Référence du dernier essai */
            reference?: string | null;
            /** @enum {string} */
            status: "PENDING" | "SUBMITTING" | "SUBMITTED" | "UNKNOWN" | "PAID_OUT" | "BLOCKED";
        };
        AdminPlatformPayoutPage: {
            hasMore: boolean;
            items: components["schemas"]["AdminPlatformPayout"][];
            /** Format: int32 */
            limit: number;
            /** Format: int32 */
            offset: number;
        };
        AdminRefund: {
            /** Format: int64 */
            amount: number;
            /** Format: int32 */
            attemptCount: number;
            /** @enum {string|null} */
            blockedReason?: "PAYER_NUMBER_UNAVAILABLE" | "PAYOUT_ALREADY_SENT" | "ACCOUNT_NOT_READY" | "INSUFFICIENT_BALANCE" | "TRANSFER_REFUSED" | "FAILED_TOO_OFTEN" | "REVIEW_REQUIRED" | null;
            /** @enum {string} */
            cause: "ORDER_REFUNDED" | "PAYMENT_DECLINED";
            /** Format: date-time */
            completedAt?: string | null;
            /** Format: date-time */
            createdAt: string;
            currency: string;
            /** Format: date */
            declaredOn?: string | null;
            /** Format: uuid */
            id: string;
            /** @enum {string} */
            mode: "TRANSFER_FROM_STORE" | "DECLARED_BY_MERCHANT";
            orderNumber: string;
            /** Format: uuid */
            paymentId: string;
            providerTransferId?: string | null;
            /** @description Référence du transfert ouvert */
            reference?: string | null;
            /** Format: uuid */
            shopId: string;
            shopName?: string | null;
            /** @enum {string} */
            status: "PENDING" | "SUBMITTING" | "SUBMITTED" | "UNKNOWN" | "COMPLETED" | "BLOCKED" | "DECLARED";
        };
        AdminAccount: {
            /** Format: uuid */
            shopId: string;
            country: string;
            /** @enum {string} */
            status: "NOT_STARTED" | "DRAFT" | "ONBOARDED" | "KYC_PENDING" | "KYC_SUBMITTED" | "KYC_FAILED" | "READY" | "SUSPENDED" | "CLOSED";
            /** Format: date-time */
            updatedAt: string;
        };
        AdminAccountPage: {
            hasMore: boolean;
            items: components["schemas"]["AdminAccount"][];
            /** Format: int32 */
            limit: number;
            /** Format: int32 */
            offset: number;
        };
        AdminRefundPage: {
            hasMore: boolean;
            items: components["schemas"]["AdminRefund"][];
            /** Format: int32 */
            limit: number;
            /** Format: int32 */
            offset: number;
        };
        AdminSummary: {
            /**
             * Format: int64
             * @description Paiements reçus pour un autre montant
             */
            amountMismatches: number;
            /**
             * Format: date-time
             * @description Dernier rapprochement de l'instance qui répond
             */
            lastReconciliationAt?: string | null;
            /**
             * Format: int64
             * @description Paiements de commande ni reversés ni remboursés
             */
            orphanPayments: number;
            payouts: components["schemas"]["AdminTransferSummary"];
            platformPayouts: components["schemas"]["AdminTransferSummary"];
            refunds: components["schemas"]["AdminTransferSummary"];
            /**
             * Format: int64
             * @description Écarts ouverts avec les relevés de Jèko
             */
            statementGaps: number;
            /**
             * Format: int64
             * @description Dossiers de risque ouverts
             */
            openRiskCases: number;
        };
        AdminTransaction: {
            /** Format: int32 */
            attempt: number;
            /** Format: date-time */
            createdAt: string;
            currency: string;
            /** Format: int64 */
            grossAmount: number;
            /** Format: uuid */
            id: string;
            /** Format: int64 */
            merchantAmount: number;
            /** Format: uuid */
            orderId: string;
            orderNumber: string;
            /** Format: int64 */
            paidAmount?: number | null;
            /** @enum {string} */
            purpose: "ORDER" | "SUBSCRIPTION";
            reference: string;
            /** Format: uuid */
            shopId: string;
            shopName?: string | null;
            /** @enum {string} */
            status: "CREATED" | "REQUESTED" | "SUCCEEDED" | "FAILED" | "EXPIRED" | "REQUEST_FAILED" | "AMOUNT_MISMATCH" | "ABANDONED";
        };
        AdminTransactionDetail: {
            journal: components["schemas"]["AdminJournalEntry"][];
            payment: components["schemas"]["AdminPayment"];
            payout?: components["schemas"]["AdminPayoutDetail"] | null;
            refund?: components["schemas"]["AdminRefund"] | null;
        };
        AdminTransactionPage: {
            hasMore: boolean;
            items: components["schemas"]["AdminTransaction"][];
            /** Format: int32 */
            limit: number;
            /** Format: int32 */
            offset: number;
        };
        AdminTransferAttempt: {
            /** Format: int64 */
            amount: number;
            /** Format: date-time */
            createdAt: string;
            errorCode?: string | null;
            /** @description Faux seulement si Jèko n'a sûrement rien reçu */
            maybeSent: boolean;
            /** Format: int32 */
            number: number;
            providerTransferId?: string | null;
            reference: string;
            /** @enum {string} */
            status: "OPEN" | "SUCCEEDED" | "FAILED";
        };
        AdminTransferSummary: {
            /** @description Nombre de transferts bloqués, par cause */
            blocked: {
                [key: string]: number;
            };
            /**
             * Format: int64
             * @description Envoyés ou incertains depuis trop longtemps
             */
            stuck: number;
        };
        PayoutReviewResponse: {
            /** @enum {string} */
            observed: "SUCCESS" | "PENDING" | "ERROR" | "ABSENT";
            payout: components["schemas"]["PayoutResponse"];
        };
        PlatformPayoutResponse: {
            /** Format: uuid */
            id: string;
            country: string;
            /** Format: date */
            businessDay: string;
            /** Format: int32 */
            chunk: number;
            /** Format: int64 */
            amount: number;
            currency: string;
            /** @enum {string} */
            status: "PENDING" | "SUBMITTING" | "SUBMITTED" | "UNKNOWN" | "PAID_OUT" | "BLOCKED";
            /**
             * @description Cause, quand le statut est BLOCKED
             * @enum {string|null}
             */
            blockedReason?: "COMPLIANCE_REQUIRED" | "INSUFFICIENT_BALANCE" | "TRANSFER_REFUSED" | "FAILED_TOO_OFTEN" | "REVIEW_REQUIRED" | null;
            /** Format: date-time */
            paidAt?: string | null;
        };
        PlatformPayoutRetryRequest: {
            /** @description Sans donnée personnelle */
            reason: string;
        };
        PlatformPayoutReviewResponse: {
            /** @enum {string} */
            observed: "SUCCESS" | "PENDING" | "ERROR" | "ABSENT";
            payout: components["schemas"]["PlatformPayoutResponse"];
        };
        RefundReviewResponse: {
            /** @enum {string} */
            observed: "SUCCESS" | "PENDING" | "ERROR" | "ABSENT";
            refund: components["schemas"]["RefundResponse"];
        };
        ReviewRequest: {
            /** @enum {string} */
            decision: "CHECK" | "NOT_SENT";
            /** @description CHECK seulement : identifiant du transfert lu dans le tableau de bord de Jèko */
            providerTransferId?: string | null;
            /** @description Sans donnée personnelle */
            reason: string;
        };
        ExportedPaymentChange: {
            kind: string;
            from?: string;
            to?: string;
            /** Format: date-time */
            at: string;
        };
        PaymentsExport: {
            /** Format: date-time */
            exportedAt: string;
            accounts: components["schemas"]["ExportedPaymentAccount"][];
        };
        ExportedPaymentAccount: {
            /** Format: uuid */
            shopId: string;
            country: string;
            businessName: string;
            status: string;
            payoutNumberMasked?: string;
            history: components["schemas"]["ExportedPaymentChange"][];
        };
        NumberCodeRequest: {
            payoutNumber?: string;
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
    readPaymentsAudit: {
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
    receive: {
        parameters: {
            query?: never;
            header?: {
                "Jeko-Signature"?: string;
                "Jeko-Event"?: string;
            };
            path: {
                shopId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description Reçu, ou déjà reçu */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Corps illisible */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Signature refusée ou boutique inconnue */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Corps de plus de 64 Ko */
            413: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    retry: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                shopId: string;
                payoutId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description Reversement remis en attente */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PayoutResponse"];
                };
            };
            /** @description auth.forbidden */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PayoutResponse"];
                };
            };
            /** @description payout.not-found */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PayoutResponse"];
                };
            };
            /** @description payout.not-retryable : il n'est pas bloqué, ou attend une vérification de l'équipe */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PayoutResponse"];
                };
            };
        };
    };
    get: {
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
            /** @description Statut NOT_STARTED si rien n'a été commencé */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PaymentAccountResponse"];
                };
            };
            /** @description auth.forbidden */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PaymentAccountResponse"];
                };
            };
        };
    };
    open: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                shopId: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["PaymentAccountRequest"];
            };
        };
        responses: {
            /** @description Compte, avec complianceUrl si une vérification est à faire */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PaymentAccountResponse"];
                };
            };
            /** @description payment-account.invalid, avec la liste des champs dans fields */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PaymentAccountResponse"];
                };
            };
            /** @description auth.forbidden, ou auth.reauthentication-required pour remplacer le numéro Wave */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PaymentAccountResponse"];
                };
            };
            /** @description payment-account.country-unavailable, payment-account.jeko-account-exists, payment-account.number-code-required, payment-account.already-active, payment-account.busy ou payment-account.closed */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PaymentAccountResponse"];
                };
            };
            /** @description payment-account.rejected : refus de Jèko, raison dans reason */
            422: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PaymentAccountResponse"];
                };
            };
            /** @description otp.locked ou otp.too-many */
            429: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PaymentAccountResponse"];
                };
            };
            /** @description payment-account.unavailable */
            503: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PaymentAccountResponse"];
                };
            };
        };
    };
    sendNumberCode: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                shopId: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["NumberCodeRequest"];
            };
        };
        responses: {
            /** @description Code envoyé */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description payment-account.invalid ou phone.invalid */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PaymentAccountResponse"];
                };
            };
            /** @description auth.forbidden, auth.reauthentication-required */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PaymentAccountResponse"];
                };
            };
            /** @description payment-account.incomplete, payment-account.same-number, payment-account.already-active ou payment-account.closed */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PaymentAccountResponse"];
                };
            };
            /** @description otp.resend-too-soon, otp.too-many ou otp.locked */
            429: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PaymentAccountResponse"];
                };
            };
            /** @description payment-account.unavailable */
            503: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PaymentAccountResponse"];
                };
            };
        };
    };
    verify: {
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
            /** @description Compte, avec complianceUrl si une vérification est à faire */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PaymentAccountResponse"];
                };
            };
            /** @description payment-account.incomplete (formulaire à envoyer), payment-account.already-active, payment-account.busy ou payment-account.closed */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PaymentAccountResponse"];
                };
            };
            /** @description payment-account.unavailable */
            503: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PaymentAccountResponse"];
                };
            };
        };
    };
    attempt: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                paymentToken: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description L'état du nouvel essai */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PaymentStatusResponse"];
                };
            };
            /** @description Jeton faux ou commande inconnue */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PaymentStatusResponse"];
                };
            };
            /** @description payment.not-retryable */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PaymentStatusResponse"];
                };
            };
            /** @description payment.too-many : réessayer après Retry-After */
            429: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PaymentStatusResponse"];
                };
            };
        };
    };
    list: {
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
            /** @description Reversements de la boutique */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PayoutResponse"][];
                };
            };
            /** @description auth.forbidden */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PayoutResponse"][];
                };
            };
        };
    };
    options: {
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
            /** @description Les listes, avec leurs identifiants */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PaymentAccountOptions"];
                };
            };
            /** @description payment-account.country-unavailable */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PaymentAccountOptions"];
                };
            };
            /** @description payment-account.unavailable */
            503: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PaymentAccountOptions"];
                };
            };
        };
    };
    status: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                paymentToken: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description L'état du paiement */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PaymentStatusResponse"];
                };
            };
            /** @description Jeton faux ou commande inconnue */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PaymentStatusResponse"];
                };
            };
            /** @description payment.too-many : réessayer après Retry-After */
            429: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PaymentStatusResponse"];
                };
            };
        };
    };
    list_1: {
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
            /** @description Remboursements de la boutique */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["RefundResponse"][];
                };
            };
            /** @description auth.forbidden */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["RefundResponse"][];
                };
            };
        };
    };
    retry_1: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                shopId: string;
                refundId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description Remboursement remis en attente */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["RefundResponse"];
                };
            };
            /** @description auth.forbidden */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["RefundResponse"];
                };
            };
            /** @description refund.not-found */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["RefundResponse"];
                };
            };
            /** @description refund.not-retryable : il n'est pas bloqué, ou la cause ne se corrige pas par une relance */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["RefundResponse"];
                };
            };
        };
    };
    list_risk_cases: {
        parameters: {
            query?: {
                status?: string;
                level?: "NONE" | "LOG" | "MERCHANT" | "REVIEW";
                limit?: number;
                offset?: number;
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
                content: {
                    "*/*": components["schemas"]["RiskSummary"][];
                };
            };
            /** @description risk.invalid-filter */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description auth.forbidden */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    get_risk_case: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: string;
            };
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
                    "*/*": components["schemas"]["RiskCaseDetail"];
                };
            };
            /** @description auth.forbidden */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description risk.case-not-found */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    note_risk_case: {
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
                "application/json": components["schemas"]["RiskNoteRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["RiskCaseDetail"];
                };
            };
            /** @description risk.invalid-reason */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description auth.forbidden */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description risk.case-not-found */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    decide_risk_case: {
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
                "application/json": components["schemas"]["RiskDecisionRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["RiskCaseDetail"];
                };
            };
            /** @description risk.invalid-reason, risk.invalid-extension */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description auth.forbidden, auth.reauthentication-required */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description risk.case-not-found */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description risk.case-not-open, risk.no-hold */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    summary: {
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
                    "*/*": components["schemas"]["AdminSummary"];
                };
            };
            /** @description auth.forbidden */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    transactions: {
        parameters: {
            query?: {
                shopId?: string;
                orderNumber?: string;
                status?: "CREATED" | "REQUESTED" | "SUCCEEDED" | "FAILED" | "EXPIRED" | "REQUEST_FAILED" | "AMOUNT_MISMATCH" | "ABANDONED";
                purpose?: "ORDER" | "SUBSCRIPTION";
                from?: string;
                to?: string;
                limit?: number;
                offset?: number;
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
                content: {
                    "*/*": components["schemas"]["AdminTransactionPage"];
                };
            };
            /** @description payment.invalid-filter */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description auth.forbidden */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    transaction: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                shopId: string;
                id: string;
            };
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
                    "*/*": components["schemas"]["AdminTransactionDetail"];
                };
            };
            /** @description auth.forbidden */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description payment.not-found */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    payouts: {
        parameters: {
            query?: {
                shopId?: string;
                status?: "PENDING" | "SUBMITTING" | "SUBMITTED" | "UNKNOWN" | "PAID_OUT" | "BLOCKED" | "HOLD" | "CANCELLED";
                blockedReason?: "ACCOUNT_NOT_READY" | "COMPLIANCE_REQUIRED" | "INSUFFICIENT_BALANCE" | "TRANSFER_REFUSED" | "FAILED_TOO_OFTEN" | "REVIEW_REQUIRED";
                limit?: number;
                offset?: number;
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
                content: {
                    "*/*": components["schemas"]["AdminPayoutPage"];
                };
            };
            /** @description payment.invalid-filter */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description auth.forbidden */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    accounts: {
        parameters: {
            query?: {
                status?: "NOT_STARTED" | "DRAFT" | "ONBOARDED" | "KYC_PENDING" | "KYC_SUBMITTED" | "KYC_FAILED" | "READY" | "SUSPENDED" | "CLOSED";
                limit?: number;
                offset?: number;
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
                content: {
                    "*/*": components["schemas"]["AdminAccountPage"];
                };
            };
            /** @description auth.forbidden */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    refunds: {
        parameters: {
            query?: {
                shopId?: string;
                status?: "PENDING" | "SUBMITTING" | "SUBMITTED" | "UNKNOWN" | "COMPLETED" | "BLOCKED" | "DECLARED";
                blockedReason?: "PAYER_NUMBER_UNAVAILABLE" | "PAYOUT_ALREADY_SENT" | "ACCOUNT_NOT_READY" | "INSUFFICIENT_BALANCE" | "TRANSFER_REFUSED" | "FAILED_TOO_OFTEN" | "REVIEW_REQUIRED";
                limit?: number;
                offset?: number;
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
                content: {
                    "*/*": components["schemas"]["AdminRefundPage"];
                };
            };
            /** @description payment.invalid-filter */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description auth.forbidden */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    platformPayouts: {
        parameters: {
            query?: {
                country?: string;
                status?: "PENDING" | "SUBMITTING" | "SUBMITTED" | "UNKNOWN" | "PAID_OUT" | "BLOCKED";
                limit?: number;
                offset?: number;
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
                content: {
                    "*/*": components["schemas"]["AdminPlatformPayoutPage"];
                };
            };
            /** @description payment.invalid-filter */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description auth.forbidden */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    reviewRefund: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                shopId: string;
                refundId: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["ReviewRequest"];
            };
        };
        responses: {
            /** @description Décision appliquée ; observed est la réponse de Jèko */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["RefundReviewResponse"];
                };
            };
            /** @description payment.invalid-reason, payment.invalid-decision */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["RefundReviewResponse"];
                };
            };
            /** @description auth.forbidden, auth.reauthentication-required */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["RefundReviewResponse"];
                };
            };
            /** @description payment.not-found */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["RefundReviewResponse"];
                };
            };
            /** @description payment.not-in-review, payment.review-too-early, payment.transfer-found, payment.transfer-mismatch, payment.busy */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["RefundReviewResponse"];
                };
            };
            /** @description payment.provider-unavailable : rien n'est modifié */
            503: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["RefundReviewResponse"];
                };
            };
        };
    };
    reviewPayout: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                shopId: string;
                payoutId: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["ReviewRequest"];
            };
        };
        responses: {
            /** @description Décision appliquée ; observed est la réponse de Jèko */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PayoutReviewResponse"];
                };
            };
            /** @description payment.invalid-reason, payment.invalid-decision */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PayoutReviewResponse"];
                };
            };
            /** @description auth.forbidden, auth.reauthentication-required */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PayoutReviewResponse"];
                };
            };
            /** @description payment.not-found */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PayoutReviewResponse"];
                };
            };
            /** @description payment.not-in-review, payment.review-too-early, payment.transfer-found, payment.transfer-mismatch, payment.busy */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PayoutReviewResponse"];
                };
            };
            /** @description payment.provider-unavailable : rien n'est modifié */
            503: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PayoutReviewResponse"];
                };
            };
        };
    };
    reviewPlatformPayout: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                payoutId: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["ReviewRequest"];
            };
        };
        responses: {
            /** @description Décision appliquée ; observed est la réponse de Jèko */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PlatformPayoutReviewResponse"];
                };
            };
            /** @description payment.invalid-reason, payment.invalid-decision */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PlatformPayoutReviewResponse"];
                };
            };
            /** @description auth.forbidden, auth.reauthentication-required */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PlatformPayoutReviewResponse"];
                };
            };
            /** @description payment.not-found */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PlatformPayoutReviewResponse"];
                };
            };
            /** @description payment.not-in-review, payment.review-too-early, payment.transfer-found, payment.transfer-mismatch, payment.busy */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PlatformPayoutReviewResponse"];
                };
            };
            /** @description payment.provider-unavailable : rien n'est modifié */
            503: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PlatformPayoutReviewResponse"];
                };
            };
        };
    };
    retryPlatformPayout: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                payoutId: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["PlatformPayoutRetryRequest"];
            };
        };
        responses: {
            /** @description Virement remis en attente */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PlatformPayoutResponse"];
                };
            };
            /** @description payment.invalid-reason, payment.invalid-decision */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PlatformPayoutResponse"];
                };
            };
            /** @description auth.forbidden, auth.reauthentication-required */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PlatformPayoutResponse"];
                };
            };
            /** @description payment.not-found */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PlatformPayoutResponse"];
                };
            };
            /** @description payment.not-retryable : il n'est pas bloqué, ou attend une vérification */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PlatformPayoutResponse"];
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
                    "*/*": components["schemas"]["PaymentsExport"];
                };
            };
            /** @description auth.reauthentication-required ou mfa.required */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PaymentsExport"];
                };
            };
            /** @description privacy.export-limit (retryAfterSeconds) */
            429: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PaymentsExport"];
                };
            };
            /** @description privacy.unavailable */
            503: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PaymentsExport"];
                };
            };
        };
    };
}
