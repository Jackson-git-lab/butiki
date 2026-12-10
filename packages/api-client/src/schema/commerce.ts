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
    "/shops/{shopId}/products": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Lister les produits
         * @description Les plus récents d'abord. Sans statut : brouillons et produits en vente. q cherche dans le nom. 100 produits par page au plus.
         */
        get: operations["listProducts"];
        put?: never;
        /**
         * Créer un produit
         * @description En brouillon si aucun statut n'est donné.
         */
        post: operations["createProduct"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/shops/{shopId}/products/{productId}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /** Lire un produit */
        get: operations["getProduct"];
        /**
         * Modifier un produit
         * @description Remplace tout le contenu. Avec version, refusé (409 product.conflict) si le produit a changé depuis sa lecture.
         */
        put: operations["updateProduct"];
        post?: never;
        /**
         * Archiver un produit
         * @description Le retire de la vente sans l'effacer : les commandes passées le référencent encore.
         */
        delete: operations["archiveProduct"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/shops/{shopId}/categories": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /** Lister les catégories */
        get: operations["listCategories"];
        put?: never;
        /** Créer une catégorie */
        post: operations["createCategory"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/shops/{shopId}/categories/{categoryId}": {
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
         * Supprimer une catégorie
         * @description Ses produits restent, sans catégorie.
         */
        delete: operations["deleteCategory"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/public/shops/{slug}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Boutique par son adresse
         * @description Sans connexion. Une boutique pas encore en ligne est renvoyée avec published = false.
         */
        get: operations["publicShop"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/public/shops/{slug}/products": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Produits en vente
         * @description Sans connexion. Seulement les produits en vente d'une boutique en ligne, les plus récents d'abord ; avec q, les plus pertinents (sans accents, début de mot, fautes de frappe).
         */
        get: operations["publicProducts"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/public/shops/{slug}/products/{productId}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Fiche produit
         * @description Sans connexion. Seulement un produit en vente.
         */
        get: operations["publicProduct"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/public/shops/{slug}/categories": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Catégories de la boutique
         * @description Sans connexion, dans l'ordre choisi.
         */
        get: operations["publicCategories"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/public/shops/{slug}/carts/{cartId}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Panier
         * @description Recalculé avec les prix et le stock du moment ; vide s'il n'existe pas.
         */
        get: operations["getCart"];
        /**
         * Remplacer le panier
         * @description Ajout, retrait et quantités : le panier complet est envoyé.
         */
        put: operations["replaceCart"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/public/shops/{slug}/carts/{cartId}/validate": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        /**
         * Valider le panier
         * @description Revérifie prix et stock avant la commande. 409 si une ligne pose problème : le corps dit laquelle (prix changé, stock insuffisant, retiré de la vente).
         */
        post: operations["validateCart"];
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
        ProductImage: {
            /** Format: uuid */
            mediaId?: string;
            url?: string;
            srcset?: string;
        };
        VariantRequest: {
            /** Format: uuid */
            id?: string;
            options?: {
                [key: string]: string;
            };
            sku?: string;
            /** Format: int64 */
            priceAmount?: number;
            /** Format: int32 */
            stockQuantity?: number;
        };
        ProductRequest: {
            /** @example Robe en wax */
            name: string;
            description?: string;
            /**
             * Format: int64
             * @example 15000
             */
            priceAmount: number;
            /** Format: int64 */
            compareAtAmount?: number;
            /** @example XOF */
            currency?: string;
            /** @enum {string} */
            status?: "DRAFT" | "ACTIVE" | "ARCHIVED";
            /** Format: uuid */
            categoryId?: string;
            attributes?: {
                [key: string]: string;
            };
            /** Format: int32 */
            stockQuantity?: number;
            /** Format: int32 */
            lowStockThreshold?: number;
            variants?: components["schemas"]["VariantRequest"][];
            images?: components["schemas"]["ProductImage"][];
            /** Format: int64 */
            version?: number;
        };
        Variant: {
            /** Format: uuid */
            id?: string;
            options?: {
                [key: string]: string;
            };
            sku?: string;
            /** Format: int64 */
            priceAmount?: number;
            /** Format: int32 */
            stockQuantity?: number;
        };
        ProductResponse: {
            /** Format: uuid */
            id?: string;
            name?: string;
            description?: string;
            /** Format: int64 */
            priceAmount?: number;
            /** Format: int64 */
            compareAtAmount?: number;
            currency?: string;
            /** @enum {string} */
            status?: "DRAFT" | "ACTIVE" | "ARCHIVED";
            /** Format: uuid */
            categoryId?: string;
            attributes?: {
                [key: string]: string;
            };
            /** Format: int32 */
            stockQuantity?: number;
            /** Format: int32 */
            lowStockThreshold?: number;
            lowStock?: boolean;
            variants?: components["schemas"]["Variant"][];
            images?: components["schemas"]["ProductImage"][];
            /** Format: int64 */
            version?: number;
            /** Format: date-time */
            createdAt?: string;
            /** Format: date-time */
            updatedAt?: string;
        };
        ProductPage: {
            items?: components["schemas"]["ProductResponse"][];
            /** Format: int32 */
            page?: number;
            /** Format: int32 */
            size?: number;
            /** Format: int64 */
            totalItems?: number;
            /** Format: int32 */
            totalPages?: number;
        };
        CategoryResponse: {
            /** Format: uuid */
            id?: string;
            name?: string;
            /** Format: int32 */
            position?: number;
        };
        Create: {
            name?: string;
        };
        PublicShopResponse: {
            /** Format: uuid */
            id?: string;
            slug?: string;
            name?: string;
            /** @enum {string} */
            template?: "FASHION" | "GROCERY" | "GENERAL";
            theme?: components["schemas"]["ShopTheme"];
            /** @enum {string} */
            status?: "DRAFT" | "PUBLISHED" | "SUSPENDED" | "CLOSED";
            published?: boolean;
            sellerName?: string;
        };
        PublicProduct: {
            /** Format: uuid */
            id?: string;
            name?: string;
            description?: string;
            /** Format: int64 */
            priceAmount?: number;
            /** Format: int64 */
            compareAtAmount?: number;
            currency?: string;
            /** Format: uuid */
            categoryId?: string;
            images?: components["schemas"]["ProductImage"][];
            options?: {
                [key: string]: string[];
            };
            inStock?: boolean;
            lowStock?: boolean;
        };
        PublicProductPage: {
            items?: components["schemas"]["PublicProduct"][];
            /** Format: int32 */
            page?: number;
            /** Format: int32 */
            size?: number;
            /** Format: int64 */
            totalItems?: number;
            /** Format: int32 */
            totalPages?: number;
        };
        PublicVariant: {
            /** Format: uuid */
            id?: string;
            options?: {
                [key: string]: string;
            };
            /** Format: int64 */
            priceAmount?: number;
            inStock?: boolean;
        };
        PublicProductDetail: {
            product?: components["schemas"]["PublicProduct"];
            attributes?: {
                [key: string]: string;
            };
            variants?: components["schemas"]["PublicVariant"][];
        };
        CartLine: {
            /** Format: uuid */
            productId?: string;
            /** Format: uuid */
            variantId?: string;
            /** Format: int32 */
            quantity?: number;
            /** Format: int64 */
            seenPriceAmount?: number;
        };
        CartRequest: {
            lines?: components["schemas"]["CartLine"][];
        };
        PricedLine: {
            /** Format: uuid */
            productId?: string;
            /** Format: uuid */
            variantId?: string;
            name?: string;
            variantLabel?: string;
            imageUrl?: string;
            /** Format: int64 */
            unitPriceAmount?: number;
            /** Format: int32 */
            quantity?: number;
            /** Format: int64 */
            totalAmount?: number;
            /** @enum {string} */
            status?: "OK" | "PRICE_CHANGED" | "INSUFFICIENT_STOCK" | "UNAVAILABLE";
            /** Format: int32 */
            available?: number;
            /** Format: int64 */
            previousPriceAmount?: number;
        };
        PricedCart: {
            /** Format: uuid */
            cartId?: string;
            lines?: components["schemas"]["PricedLine"][];
            /** Format: int64 */
            totalAmount?: number;
            currency?: string;
            /** Format: int32 */
            itemCount?: number;
            ready?: boolean;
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
    listProducts: {
        parameters: {
            query?: {
                q?: string;
                status?: "DRAFT" | "ACTIVE" | "ARCHIVED";
                categoryId?: string;
                page?: number;
                size?: number;
            };
            header?: never;
            path: {
                shopId: string;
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
                    "*/*": components["schemas"]["ProductPage"];
                };
            };
        };
    };
    createProduct: {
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
                "application/json": components["schemas"]["ProductRequest"];
            };
        };
        responses: {
            /** @description Produit créé */
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ProductResponse"];
                };
            };
            /** @description product.invalid (champs dans fields) ou category.unknown */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description catalog.quota-reached : plafond de produits de l'offre atteint */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    getProduct: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                shopId: string;
                productId: string;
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
                    "*/*": components["schemas"]["ProductResponse"];
                };
            };
            /** @description catalog.not-found */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    updateProduct: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                shopId: string;
                productId: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["ProductRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ProductResponse"];
                };
            };
            /** @description product.conflict ou catalog.quota-reached */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    archiveProduct: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                shopId: string;
                productId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description Produit archivé */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    listCategories: {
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
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["CategoryResponse"][];
                };
            };
        };
    };
    createCategory: {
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
                "application/json": components["schemas"]["Create"];
            };
        };
        responses: {
            /** @description Catégorie créée */
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["CategoryResponse"];
                };
            };
            /** @description category.exists */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    deleteCategory: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                shopId: string;
                categoryId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description Catégorie supprimée */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    publicShop: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                slug: string;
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
                    "*/*": components["schemas"]["PublicShopResponse"];
                };
            };
            /** @description Aucune boutique à cette adresse */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    publicProducts: {
        parameters: {
            query?: {
                q?: string;
                categoryId?: string;
                page?: number;
                size?: number;
            };
            header?: never;
            path: {
                slug: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description Une page de produits */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PublicProductPage"];
                };
            };
            /** @description Boutique inconnue ou pas encore en ligne */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    publicProduct: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                slug: string;
                productId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description Le produit et ses déclinaisons */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PublicProductDetail"];
                };
            };
            /** @description Boutique pas en ligne, ou produit absent ou retiré de la vente */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    publicCategories: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                slug: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description Les catégories */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["CategoryResponse"][];
                };
            };
            /** @description Boutique inconnue ou pas encore en ligne */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    getCart: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                slug: string;
                cartId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description Le panier */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PricedCart"];
                };
            };
            /** @description Boutique inconnue ou pas encore en ligne */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    replaceCart: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                slug: string;
                cartId: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["CartRequest"];
            };
        };
        responses: {
            /** @description Le panier recalculé */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PricedCart"];
                };
            };
            /** @description Trop de lignes (cart.invalid) */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Boutique inconnue ou pas encore en ligne */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    validateCart: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                slug: string;
                cartId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description Panier prêt pour la commande */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PricedCart"];
                };
            };
            /** @description Boutique inconnue ou pas encore en ligne */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Panier vide ou à corriger */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PricedCart"];
                };
            };
        };
    };
}
