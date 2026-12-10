// Généré depuis contracts/openapi/commerce.json par `pnpm api:generate`. Ne pas modifier à la main.

export interface paths {
    "/shops": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        /**
         * Créer une boutique
         * @description Le compte connecté en devient propriétaire. Le jeton d'accès actuel ne le sait pas encore : le front appelle ensuite /auth/refresh pour obtenir un jeton de cette boutique.
         */
        post: operations["create"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/shops/{shopId}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Lire sa boutique
         * @description Réservé au propriétaire et aux employés de la boutique.
         */
        get: operations["get"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/shops/slug-available": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * L'adresse est-elle libre ?
         * @description Format, adresses réservées, puis adresses déjà prises. Indicatif : la création revérifie.
         */
        get: operations["slugAvailable"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/shops/{shopId}/legal": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Informations légales du vendeur
         * @description 204 tant qu'elles n'ont pas été saisies.
         */
        get: operations["legal"];
        /**
         * Enregistrer les informations légales
         * @description Nom, adresse, e-mail et téléphone obligatoires (loi n° 2013-546, art. 5). Réservé au propriétaire.
         */
        put: operations["changeLegal"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/shops/{shopId}/publish": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        /**
         * Publier la boutique
         * @description Ouvre la vitrine au public. Sans effet si elle l'est déjà. Réservé au propriétaire.
         */
        post: operations["publish"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/shops/{shopId}/unpublish": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        /**
         * Dépublier la boutique
         * @description La vitrine n'est plus visible ; rien n'est effacé.
         */
        post: operations["unpublish"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/shops/{shopId}/theme": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        /**
         * Changer l'apparence
         * @description Modèle, couleur, logo, bannière, phrase d'accueil, pages À propos et Contact. Remplace toute l'apparence ; la révision augmente et le cache de la vitrine est vidé.
         */
        put: operations["changeTheme"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/shops/{shopId}/media": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        /**
         * Préparer l'envoi d'une image
         * @description JPEG, PNG ou WebP, 10 Mo au plus. Renvoie une URL signée valable 10 minutes : le navigateur y envoie le fichier directement, puis appelle complete.
         */
        post: operations["startMediaUpload"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/shops/{shopId}/media/{mediaId}/complete": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        /**
         * Confirmer l'envoi
         * @description Vérifie que le fichier est arrivé, puis génère les tailles en arrière-plan : relire le média jusqu'à READY ou FAILED.
         */
        post: operations["completeMediaUpload"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/shops/{shopId}/media/{mediaId}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Lire un média
         * @description Les tailles sont là quand le statut est READY.
         */
        get: operations["getMedia"];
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
        CreateShopRequest: {
            /** @example Chez Awa */
            name: string;
            /** @example chez-awa */
            slug: string;
            /** @enum {string} */
            category: "FASHION_BEAUTY" | "FOOD" | "CRAFTS" | "ELECTRONICS" | "HOME" | "OTHER";
            /** @enum {string} */
            template: "FASHION" | "GROCERY" | "GENERAL";
            /** @example #0f766e */
            primaryColor?: string;
        };
        ShopResponse: {
            /** Format: uuid */
            id?: string;
            slug?: string;
            name?: string;
            /** @enum {string} */
            category?: "FASHION_BEAUTY" | "FOOD" | "CRAFTS" | "ELECTRONICS" | "HOME" | "OTHER";
            /** @enum {string} */
            template?: "FASHION" | "GROCERY" | "GENERAL";
            theme?: components["schemas"]["ShopTheme"];
            /** @enum {string} */
            status?: "DRAFT" | "PUBLISHED" | "SUSPENDED" | "CLOSED";
            legalComplete?: boolean;
            /** Format: date-time */
            publishedAt?: string;
            /** Format: date-time */
            createdAt?: string;
        };
        ShopTheme: {
            /** Format: int32 */
            revision?: number;
            primaryColor?: string;
            logoUrl?: string;
            bannerUrl?: string;
            tagline?: string;
            about?: string;
            contact?: components["schemas"]["Contact"];
        };
        /** @enum {string} */
        Reason: "INVALID" | "RESERVED" | "TAKEN";
        SlugAvailability: {
            slug?: string;
            available?: boolean;
            reason?: components["schemas"]["Reason"];
        };
        SellerLegalInfo: {
            /** @example Awa Koné */
            sellerName: string;
            /** @example Cocody Riviera 2, Abidjan */
            address: string;
            /** @example awa@example.com */
            email: string;
            /** @example +2250712345678 */
            phone: string;
            /** @example CI-ABJ-2024-B-12345 */
            rccm?: string;
            taxpayerNumber?: string;
            shareCapital?: string;
            taxesIncluded?: boolean;
        };
        Contact: {
            phone?: string;
            address?: string;
            hours?: string;
        };
        AppearanceRequest: {
            /** @enum {string} */
            template?: "FASHION" | "GROCERY" | "GENERAL";
            theme?: components["schemas"]["ShopTheme"];
        };
        UploadRequest: {
            contentType?: string;
            /** Format: int64 */
            sizeBytes?: number;
        };
        UploadResponse: {
            /** Format: uuid */
            mediaId?: string;
            /** Format: uri */
            uploadUrl?: string;
            headers?: {
                [key: string]: string;
            };
            /** Format: date-time */
            expiresAt?: string;
        };
        Size: {
            /** Format: int32 */
            width?: number;
            /** Format: uri */
            url?: string;
        };
        MediaResponse: {
            /** Format: uuid */
            id?: string;
            /** @enum {string} */
            status?: "PENDING_UPLOAD" | "PROCESSING" | "READY" | "FAILED";
            /** Format: int32 */
            width?: number;
            /** Format: int32 */
            height?: number;
            sizes?: components["schemas"]["Size"][];
            srcset?: string;
            failureReason?: string;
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
    create: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["CreateShopRequest"];
            };
        };
        responses: {
            /** @description Boutique créée, en brouillon */
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ShopResponse"];
                };
            };
            /** @description shop.incomplete, shop.name-invalid, shop.color-invalid, slug.invalid ou slug.reserved */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ShopResponse"];
                };
            };
            /** @description slug.taken ou shop.limit-reached */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ShopResponse"];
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
            /** @description La boutique */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ShopResponse"];
                };
            };
            /** @description auth.forbidden : le jeton ne donne pas accès à cette boutique */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ShopResponse"];
                };
            };
        };
    };
    slugAvailable: {
        parameters: {
            query: {
                slug: string;
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description Disponibilité de l'adresse */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["SlugAvailability"];
                };
            };
        };
    };
    legal: {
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
            /** @description Les informations enregistrées */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["SellerLegalInfo"];
                };
            };
            /** @description Pas encore saisies */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["SellerLegalInfo"];
                };
            };
        };
    };
    changeLegal: {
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
                "application/json": components["schemas"]["SellerLegalInfo"];
            };
        };
        responses: {
            /** @description La boutique, à jour */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ShopResponse"];
                };
            };
            /** @description legal.invalid, avec la liste des champs dans fields */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ShopResponse"];
                };
            };
        };
    };
    publish: {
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
            /** @description La boutique, publiée */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ShopResponse"];
                };
            };
            /** @description shop.legal-incomplete (informations légales à compléter) ou shop.not-publishable (boutique suspendue ou fermée) */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ShopResponse"];
                };
            };
        };
    };
    unpublish: {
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
            /** @description La boutique, redevenue brouillon */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ShopResponse"];
                };
            };
        };
    };
    changeTheme: {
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
                "application/json": components["schemas"]["AppearanceRequest"];
            };
        };
        responses: {
            /** @description Boutique avec sa nouvelle apparence */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ShopResponse"];
                };
            };
            /** @description theme.invalid, avec la liste des champs dans fields */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    startMediaUpload: {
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
                "application/json": components["schemas"]["UploadRequest"];
            };
        };
        responses: {
            /** @description URL d'envoi */
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["UploadResponse"];
                };
            };
            /** @description media.unsupported-type ou media.too-large */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    completeMediaUpload: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                shopId: string;
                mediaId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description Traitement lancé */
            202: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["MediaResponse"];
                };
            };
            /** @description media.not-uploaded : fichier absent ou de la mauvaise taille */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    getMedia: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                shopId: string;
                mediaId: string;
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
                    "*/*": components["schemas"]["MediaResponse"];
                };
            };
            /** @description media.not-found */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
}
