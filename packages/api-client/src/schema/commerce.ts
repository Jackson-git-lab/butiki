// Généré depuis contracts/openapi/commerce.json par `pnpm api:generate`. Ne pas modifier à la main.

export interface paths {
    "/admin/audit": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Journal de Commerce
         * @description ADMIN seulement. Modération, fermetures et vérifications des boutiques, décisions sur les signalements, offres, périodes saisies à la main et consultations de commandes. Pour la suite, before et beforeId reprennent la date et l'identifiant de la dernière ligne reçue.
         */
        get: operations["readCommerceAudit"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/admin/orders/search": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        /**
         * Rechercher des commandes
         * @description SUPPORT ou ADMIN, en lecture seule. Par téléphone complet, par boutique et numéro de commande, ou les dernières commandes d'une boutique ; 50 résultats et 90 jours au plus. Le téléphone du client est masqué. Chaque recherche est journalisée.
         */
        post: operations["searchSupportOrders"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/admin/orders/{shopId}/{orderId}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Voir une commande
         * @description SUPPORT ou ADMIN, en lecture seule. Statuts, articles, montants, commune, nom et téléphone masqué. Chaque lecture est journalisée.
         */
        get: operations["readSupportOrder"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/admin/overview": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Tableau de bord
         * @description SUPPORT ou ADMIN. Boutiques par pays et statut, commandes et volume des 30 derniers jours par devise, abonnements et éléments à traiter. Calculé au plus toutes les 5 minutes.
         */
        get: operations["readAdminOverview"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/admin/reports": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Lister les signalements
         * @description SUPPORT ou ADMIN. Les plus récents d'abord, par statut (ouverts par défaut), 100 au plus par page.
         */
        get: operations["listProductReports"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/admin/reports/products/{shopId}/{productId}/restore": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        /**
         * Rétablir un produit retiré
         * @description ADMIN seulement, avec une authentification récente et un motif. Le produit reste en brouillon : le commerçant le remet en vente.
         */
        post: operations["restoreProduct"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/admin/reports/{id}/decision": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        /**
         * Traiter un signalement
         * @description ADMIN seulement, avec une authentification de moins de 10 minutes et un motif. UPHOLD retire le produit signalé et clôt ses autres signalements ouverts ; DISMISS classe sans suite. La décision est journalisée.
         */
        post: operations["decideProductReport"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/admin/reports/{id}/erasure": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        /**
         * Effacer le contenu personnel d'un signalement
         * @description ADMIN seulement, avec une authentification récente et un motif. Efface le commentaire et l'empreinte d'adresse, pour une demande d'effacement reçue par e-mail.
         */
        post: operations["eraseProductReport"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/admin/shops": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Lister les boutiques
         * @description SUPPORT ou ADMIN. De la plus récente à la plus ancienne ; filtres facultatifs par modération (ACTIVE, SUSPENDED, BANNED), statut de publication et pays ; recherche q sur le nom ou l'adresse (60 caractères au plus). Aucune information légale ni contact dans la liste.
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
    "/admin/shops/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Voir une boutique
         * @description SUPPORT ou ADMIN. La fiche, les contacts publiés par la boutique en ligne et l'historique des décisions de modération, du plus récent au plus ancien.
         */
        get: operations["get_2"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/admin/shops/{id}/moderation": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        /**
         * Suspendre, bannir ou réactiver une boutique
         * @description ADMIN seulement, avec une authentification de moins de 10 minutes et un motif de 3 à 500 caractères. La vitrine, le panier et les commandes sont fermés ; rien n'est supprimé. SUSPEND depuis ACTIVE, BAN depuis ACTIVE ou SUSPENDED, REACTIVATE depuis SUSPENDED ou BANNED. Chaque décision écrit une ligne du journal en ajout seul et publie commerce.shop.moderated.
         */
        post: operations["moderate"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/admin/shops/{id}/reopening": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        /**
         * Rouvrir une boutique fermée
         * @description ADMIN seulement, avec une authentification de moins de 10 minutes et un motif de 3 à 500 caractères, dans les 30 jours qui suivent la fermeture. La boutique redevient un brouillon. Si le compte de paiement était déjà fermé, il n'est pas rétabli.
         */
        post: operations["reopen"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/admin/shops/{shopId}/subscription/manual-period": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        /**
         * Enregistrer une période payée hors ligne
         * @description ADMIN seulement, avec une authentification de moins de 10 minutes : pays sans paiement en ligne, ou incident. La période est payée tout de suite, sans frais de paiement ; la boutique redevient publiable et sa pause est levée.
         */
        post: operations["activate"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/orders": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        /**
         * Passer commande
         * @description Prix, frais de livraison et frais de paiement sont recalculés par le serveur. Le client envoie le montant qu'il a vu : s'il diffère, la commande est refusée. Avec la même clé d'idempotence et le même contenu, un nouvel envoi renvoie la commande déjà créée, sans le jeton de suivi (donné une seule fois, à la création : la base n'en garde que l'empreinte). Avec promoCode, la remise est déduite des articles ; un code refusé rend 409 promo.rejected, sans commande.
         */
        post: operations["placeOrder"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/orders/mine": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Mes commandes dans une boutique
         * @description Seulement les commandes passées avec ce compte, 10 par page, les plus récentes d'abord. Les commandes passées en invité n'y sont pas.
         */
        get: operations["listBuyerOrders"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/orders/mine/addresses": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Mes adresses de livraison
         * @description Les 5 dernières adresses distinctes saisies sur les commandes de ce compte dans la boutique. Les adresses de la fiche client ne sont jamais renvoyées.
         */
        get: operations["listBuyerAddresses"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/orders/mine/export": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Exporter mes commandes et mes boutiques
         * @description Commandes passées par le compte ou avec ses contacts vérifiés, fiches clients à ces contacts, boutiques possédées avec abonnement et factures, boutiques qui ont bloqué son numéro. Une commande trouvée par son seul numéro sort sans nom ni adresse. Authentification de moins de 10 minutes, avec le second facteur s'il est activé ; 5 exports par jour.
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
    "/orders/mine/{orderId}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /** Détail d'une de mes commandes */
        get: operations["getBuyerOrder"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/public/domains/{host}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Boutique d'un domaine
         * @description Sans connexion. Domaines prouvés seulement.
         */
        get: operations["publicDomain"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/public/plans": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Offres et prix d'un pays
         * @description Prix dans la devise du pays, sans conversion. available vaut false pour une offre sans prix dans cette devise ; les frais ne sont donnés que si le pays peut payer en ligne.
         */
        get: operations["plans"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/public/renewals/{token}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Page du lien de renouvellement
         * @description L'offre, la période due et le prix avec les frais. Rien d'autre : ni facture, ni donnée personnelle, ni changement d'offre.
         */
        get: operations["page"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/public/renewals/{token}/checkout": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        /**
         * Payer la période du lien
         * @description Ouvre l'échéance de cette seule période (ou rend celle qui est ouverte) et demande le paiement. Même réponse qu'un paiement lancé depuis le back-office.
         */
        post: operations["checkout_1"];
        delete?: never;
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
    "/public/shops/{slug}/ads": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Publicités de la boutique
         * @description Sans connexion. Seulement ce qui est affiché et pas terminé, dans le fuseau du pays.
         */
        get: operations["publicAds"];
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
         * @description Recalculé avec les prix et le stock du moment ; vide s'il n'existe pas. Avec promo, la remise du code est déduite des articles ; un code refusé n'empêche pas le panier : il est rendu sans remise, avec promoProblem.
         */
        get: operations["getCart"];
        /**
         * Remplacer le panier
         * @description Ajout, retrait et quantités : le panier complet est envoyé. Les produits inconnus de la boutique sont rendus indisponibles et ne sont pas enregistrés.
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
         * @description Revérifie prix et stock avant la commande. 409 si une ligne pose problème : le corps dit laquelle (prix changé, stock insuffisant, retiré de la vente). Avec la livraison choisie, paymentOptions donne les frais et le montant à payer par moyen de paiement.
         */
        post: operations["validateCart"];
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
    "/public/shops/{slug}/delivery": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Livraison de la boutique
         * @description Zones (communes, prix, délai), retrait, livraison offerte, moyens de paiement et, pour le paiement en ligne, les taux de ses frais.
         */
        get: operations["getShopDelivery"];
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
         * @description Sans connexion. Seulement les produits en vente d'une boutique en ligne, les plus récents d'abord ; avec q, les plus pertinents (sans accents, début de mot, fautes de frappe). Avec promo, seulement les produits au prix barré ; q et categoryId sont alors ignorés.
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
    "/public/shops/{slug}/products/facets": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Filtres proposés
         * @description Sans connexion, offres avec recherche avancée. Fourchette de prix et options des variantes (Taille, Couleur…) des produits en vente, pour construire les filtres.
         */
        get: operations["facets"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/public/shops/{slug}/products/search": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Recherche avancée
         * @description Sans connexion, offres avec recherche avancée. Plein texte sans accents ni casse (début de mot, fautes de frappe légères), filtres, tris et pagination par curseur : rendre `nextCursor` tel quel dans `cursor` pour la page suivante, avec les mêmes autres paramètres. Sans `q`, les produits les plus récents d'abord.
         */
        get: operations["search"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/public/shops/{slug}/products/suggest": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Suggestions pendant la saisie
         * @description Sans connexion, offres avec recherche avancée. Au plus 8 noms de produits en vente qui commencent par ce qui est tapé (2 lettres au moins), gardés 60 s dans Valkey.
         */
        get: operations["suggest"];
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
    "/public/shops/{slug}/reports": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        /**
         * Signaler un produit ou la boutique
         * @description Sans connexion. La réponse est la même que le signalement soit gardé ou non (boutique ou produit inconnu, déjà signalé, plus de 5 par heure depuis la même adresse).
         */
        post: operations["reportToShop"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/public/shops/{slug}/sms-subscription/{token}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Lire l'accord aux offres par SMS
         * @description Aucune donnée personnelle.
         */
        get: operations["getSmsSubscription"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/public/shops/{slug}/sms-subscription/{token}/stop": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        /**
         * Ne plus recevoir les offres par SMS
         * @description Retire l'accord ; sûr à répéter.
         */
        post: operations["stopSmsOffers"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/public/tracking/{token}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Suivre une commande
         * @description Avancement de la commande dont le lien de suivi contient ce jeton : numéro, statut, historique, boutique, articles, total et mode de livraison. Aucune donnée personnelle du client. Un jeton inconnu et un jeton malformé reçoivent la même réponse 404.
         */
        get: operations["track"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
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
    "/shops/{shopId}/ads": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Lister les publicités
         * @description Bannières, emplacements, bandeau et vente flash.
         */
        get: operations["listShopAds"];
        put?: never;
        /**
         * Ajouter une publicité
         * @description En dernière place. 5 bannières et 4 emplacements au plus. L'image est un média prêt de la boutique ; la cible est une page de la boutique, jamais une adresse libre.
         */
        post: operations["createShopAd"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/shops/{shopId}/ads/order": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        /**
         * Changer l'ordre
         * @description Tous les identifiants des bannières, ou des emplacements, dans le nouvel ordre.
         */
        put: operations["reorderShopAds"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/shops/{shopId}/ads/settings": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        /**
         * Bandeau et vente flash
         * @description Remplace les deux. 5 messages de 70 caractères au plus ; la fin de la vente flash est à venir, un an au plus.
         */
        put: operations["changeShopAdSettings"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/shops/{shopId}/ads/{adId}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        /**
         * Modifier une publicité
         * @description Remplace ses réglages. If-Match porte la version lue.
         */
        put: operations["updateShopAd"];
        post?: never;
        /**
         * Supprimer une publicité
         * @description L'image reste parmi les médias de la boutique.
         */
        delete: operations["deleteShopAd"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/shops/{shopId}/blocked-phones": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Lister les numéros bloqués
         * @description Les derniers bloqués d'abord. 100 numéros par page au plus.
         */
        get: operations["listBlockedPhones"];
        put?: never;
        /**
         * Bloquer un numéro
         * @description Les nouvelles commandes passées avec ce numéro sont refusées, sans que l'acheteur sache pourquoi. Les commandes déjà passées ne changent pas. Redemander ne change rien.
         */
        post: operations["blockPhone"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/shops/{shopId}/blocked-phones/{blockedPhoneId}": {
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
         * Débloquer un numéro
         * @description Sans effet s'il n'est plus bloqué.
         */
        delete: operations["unblockPhone"];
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
    "/shops/{shopId}/closure": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Où en est la fermeture
         * @description 204 si la boutique n'est pas fermée.
         */
        get: operations["closure"];
        put?: never;
        /**
         * Fermer la boutique
         * @description Réservé au propriétaire, avec une authentification de moins de 10 minutes et le nom de la boutique retapé. La vitrine est fermée et l'abonnement s'arrête. L'argent en cours est reversé ou remboursé avant la fermeture du compte de paiement. 30 jours plus tard, après un avis, l'identité du vendeur, les photos et l'identité des clients sont effacées ; les montants et les factures restent. Sans effet si la boutique est déjà fermée.
         */
        post: operations["close"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/shops/{shopId}/customers": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Lister les clients
         * @description Les derniers acheteurs d'abord. La recherche porte sur le nom, le téléphone et l'e-mail. Les clients effacés n'y figurent plus. 100 clients par page au plus.
         */
        get: operations["listCustomers"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/shops/{shopId}/customers/{customerId}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Lire la fiche d'un client
         * @description Coordonnées, consentements, adresses de livraison et 50 dernières commandes.
         */
        get: operations["getCustomer"];
        /**
         * Corriger le nom et l'e-mail d'un client
         * @description Remplace le nom et l'e-mail. Le téléphone ne change pas : il identifie le client.
         */
        put: operations["updateCustomer"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/shops/{shopId}/customers/{customerId}/erasure": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        /**
         * Effacer un client
         * @description Supprime nom, téléphone, e-mail, consentements, adresses et lien avec son compte, y compris dans ses commandes, qui restent pour la comptabilité avec leurs montants. Irréversible. Les liens de suivi de ses commandes cessent de fonctionner. Refusé tant qu'une de ses commandes n'est pas terminée. Redemander l'effacement rend le même résultat. Réservé au propriétaire, avec une authentification de moins de 10 minutes.
         */
        post: operations["eraseCustomer"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/shops/{shopId}/customers/{customerId}/export": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Exporter les données d'un client
         * @description Fiche, adresses et commandes complètes, en JSON à télécharger. Réservé au propriétaire, avec une authentification de moins de 10 minutes.
         */
        get: operations["exportCustomer"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/shops/{shopId}/customers/{customerId}/marketing-consent/revoke": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        /**
         * Retirer un consentement marketing
         * @description Retire le consentement SMS ou e-mail du client (sms ou email à false). Un consentement ne se donne pas ici : seul le client le donne, à la commande. Redemander ne change rien.
         */
        post: operations["revokeMarketingConsent"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/shops/{shopId}/dashboard": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Lire l'accueil
         * @description Ventes du jour et de la semaine (fuseau du pays de la boutique, commandes annulées ou remboursées exclues), commandes à traiter et produits en stock bas.
         */
        get: operations["getDashboard"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/shops/{shopId}/delivery": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Réglages de livraison
         * @description Zones dans l'ordre de création.
         */
        get: operations["getDelivery"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/shops/{shopId}/delivery/options": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        /**
         * Enregistrer les options
         * @description Retrait, paiement à la livraison, livraison offerte.
         */
        put: operations["saveDeliveryOptions"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/shops/{shopId}/delivery/pickup-points": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Lister les points de retrait
         * @description Actifs ou non, dans l'ordre d'ajout.
         */
        get: operations["listPickupPoints"];
        put?: never;
        /**
         * Ajouter un point de retrait
         * @description Dix au plus par boutique.
         */
        post: operations["createPickupPoint"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/shops/{shopId}/delivery/pickup-points/{pointId}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        /**
         * Modifier un point de retrait
         * @description Remplace tous les champs.
         */
        put: operations["updatePickupPoint"];
        post?: never;
        /**
         * Supprimer un point de retrait
         * @description Les commandes déjà passées gardent son nom et son adresse.
         */
        delete: operations["deletePickupPoint"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/shops/{shopId}/delivery/zones": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        /** Ajouter une zone */
        post: operations["createZone"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/shops/{shopId}/delivery/zones/{zoneId}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        /**
         * Modifier une zone
         * @description Remplace nom, communes, prix et délai.
         */
        put: operations["updateZone"];
        post?: never;
        /** Supprimer une zone */
        delete: operations["deleteZone"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/shops/{shopId}/domains": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Domaines personnalisés
         * @description Saisis, à pointer et servis.
         */
        get: operations["listDomains"];
        put?: never;
        /**
         * Ajouter un domaine
         * @description Deux au plus (www et domaine nu). Offres Pro et Business. Le domaine n'est servi qu'après contrôle de ses enregistrements DNS.
         */
        post: operations["addDomain"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/shops/{shopId}/domains/{domainId}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post?: never;
        /** Retirer un domaine */
        delete: operations["removeDomain"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/shops/{shopId}/domains/{domainId}/check": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        /**
         * Contrôler un domaine
         * @description Interroge le DNS maintenant ; le contrôle a aussi lieu chaque jour. 10 demandes par heure.
         */
        post: operations["checkDomain"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/shops/{shopId}/domains/{domainId}/primary": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        /**
         * Choisir le domaine principal
         * @description L'autre domaine renvoie vers lui. Le sous-domaine reste ouvert.
         */
        put: operations["setPrimaryDomain"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/shops/{shopId}/exports/invoices.csv": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Exporter les factures d'abonnement
         * @description CSV des factures émises pendant la période, une ligne par ligne de facture (les frais de paiement ont la leur). Jours de la boutique, au plus 366, pas dans le futur ; au plus 20 000 lignes. Réservé au propriétaire, avec une authentification de moins de 10 minutes.
         */
        get: operations["exportInvoices"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/shops/{shopId}/exports/sales.csv": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Exporter les ventes
         * @description CSV des ventes et des remboursements de la période, une ligne par opération, sans donnée sur les clients. Une vente est datée de son paiement en ligne ou, à la livraison, de la remise au client. Jours de la boutique, au plus 366, pas dans le futur ; au plus 20 000 lignes. Réservé au propriétaire, avec une authentification de moins de 10 minutes.
         */
        get: operations["exportSales"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/shops/{shopId}/invoices": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Factures de la boutique
         * @description Les factures d'abonnement, les plus récentes d'abord. pdfAvailable est faux tant que le PDF n'est pas rangé (quelques minutes au plus). Réservé au propriétaire.
         */
        get: operations["listInvoices"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/shops/{shopId}/invoices/{invoiceId}/pdf": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Télécharger une facture
         * @description Le PDF, lu dans le compartiment privé et envoyé en pièce jointe. Réservé au propriétaire.
         */
        get: operations["downloadInvoice"];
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
    "/shops/{shopId}/orders": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Lister les commandes
         * @description Les plus récentes d'abord, filtrables par statut. 100 commandes par page au plus.
         */
        get: operations["listOrders"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/shops/{shopId}/orders/{orderId}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Lire une commande
         * @description Avec son historique et les statuts possibles ensuite.
         */
        get: operations["getOrder"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/shops/{shopId}/orders/{orderId}/refund": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        /**
         * Rembourser une commande
         * @description TRANSFER_FROM_STORE : Paiements rend le prix au numéro du payeur, depuis le magasin de la boutique, tant que le reversement n'est pas parti. DECLARED_BY_MERCHANT : le commerçant a remboursé lui-même (amount et declaredOn obligatoires). Les frais d'encaissement ne sont pas rendus. Redemander le remboursement d'une commande déjà remboursée ne change rien, sauf pour déclarer un remboursement quand le transfert est bloqué. Réservé au propriétaire.
         */
        post: operations["refund"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/shops/{shopId}/orders/{orderId}/status": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        /**
         * Changer le statut
         * @description PREPARING, SHIPPED, DELIVERED ou CANCELLED. Redemander le statut déjà atteint rend la commande sans rien changer. La livraison sort le stock, l'annulation le rend.
         */
        post: operations["changeStatus"];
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
    "/shops/{shopId}/products/import": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        /**
         * Importer des produits (CSV)
         * @description Fichier CSV en UTF-8, 2 Mo et 2 000 lignes au plus. Les produits sont repérés par leur référence (SKU) : un SKU connu est mis à jour, un SKU nouveau est créé en brouillon. Avec dryRun=true, rien n'est écrit : le rapport dit ce qui se passerait, ligne par ligne. Les images ne sont pas importées dans cette version.
         */
        post: operations["importProducts"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/shops/{shopId}/products/import/template.csv": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Modèle de fichier d'import
         * @description CSV avec les colonnes attendues et trois lignes d'exemple, à ouvrir dans un tableur.
         */
        get: operations["template"];
        put?: never;
        post?: never;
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
    "/shops/{shopId}/promo-codes": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Lister les codes promo
         * @description Les plus récents d'abord, avec leur nombre d'utilisations (usedCount). Le filtre status garde les codes ACTIVE (en cours), SCHEDULED (pas encore commencés), EXPIRED (fin passée) ou INACTIVE (désactivés).
         */
        get: operations["listPromoCodes"];
        put?: never;
        /**
         * Créer un code promo
         * @description La devise est celle de la boutique : elle n'est jamais lue dans la demande.
         */
        post: operations["createPromoCode"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/shops/{shopId}/promo-codes/{promoCodeId}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        /**
         * Modifier un code promo
         * @description Remplace les réglages. If-Match porte la version lue (version du code) : refusé si le code a changé depuis. Le code et sa nature ne changent plus une fois le code utilisé.
         */
        put: operations["updatePromoCode"];
        post?: never;
        /**
         * Supprimer un code promo
         * @description Seulement s'il n'a jamais servi ; sinon le désactiver.
         */
        delete: operations["deletePromoCode"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/shops/{shopId}/promo-codes/{promoCodeId}/activate": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        /**
         * Activer un code promo
         * @description Sans effet s'il est déjà actif.
         */
        post: operations["activatePromoCode"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/shops/{shopId}/promo-codes/{promoCodeId}/deactivate": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        /**
         * Désactiver un code promo
         * @description Le code n'est plus accepté ; les commandes déjà passées gardent leur remise.
         */
        post: operations["deactivatePromoCode"];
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
    "/shops/{shopId}/sms-subscribers": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /** Compter les clients qui ont accepté les offres par SMS */
        get: operations["countSmsSubscribers"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/shops/{shopId}/stats/overview": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Lire les statistiques
         * @description Chiffre d'affaires, ventes, panier moyen, courbe, commandes par statut, paiements en ligne, produits les plus vendus et stock bas, avec l'évolution par rapport à la période précédente de même durée. Seules les commandes payées comptent dans les ventes. Période : 7, 30 ou 90 derniers jours (30 par défaut), ou des dates (jours de la boutique, au plus 366 jours, pas dans le futur). Réponse gardée 60 secondes.
         */
        get: operations["getStats"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/shops/{shopId}/subscription": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Abonnement de la boutique
         * @description Statut, offre, dates, échéance ouverte, possibilité de payer en ligne, produits utilisés et plafonds. Réservé au propriétaire.
         */
        get: operations["get_1"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/shops/{shopId}/subscription/checkout": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * État de la dernière échéance
         * @description La dernière échéance de la boutique : à payer, payée ou remplacée, avec le jeton de paiement. Réservé au propriétaire.
         */
        get: operations["latest"];
        put?: never;
        /**
         * Payer l'abonnement
         * @description Ouvre l'échéance à payer (ou rend celle qui est ouverte : une seule par boutique) et demande le paiement à Paiements. Le jeton rendu ouvre la page de paiement de Paiements. Chaque appel est sans danger : un paiement ouvert ou déjà fait n'est pas recréé. Réservé au propriétaire.
         */
        post: operations["checkout"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/shops/{shopId}/team-invitations": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        /**
         * Inviter un employé
         * @description Par e-mail ou par téléphone. Le lien n'est rendu qu'ici et au renvoi. Réservé au propriétaire, avec une authentification de moins de 10 minutes.
         */
        post: operations["inviteMember"];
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
    "/admin/plans": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Offres et tarifs
         * @description SUPPORT ou ADMIN. Toutes les offres, proposées ou non, avec leurs plafonds, leurs fonctions, les prix en vigueur et à venir, et la durée de l'essai.
         */
        get: operations["listAdminPlans"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/admin/plans/{code}/availability": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        /**
         * Proposer ou retirer une offre
         * @description ADMIN seulement, avec une authentification récente. Une offre sans prix en vigueur ne peut pas être proposée ; l'offre appliquée à l'ouverture des boutiques reste proposée. Les abonnements existants ne changent pas. Le changement est journalisé.
         */
        put: operations["setAdminPlanAvailability"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/admin/plans/{code}/prices": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        /**
         * Ajouter un prix à une offre
         * @description ADMIN seulement, avec une authentification récente. Le prix s'applique à partir de sa date, 30 jours au moins plus tard sauf pour le premier prix d'une devise. Une échéance déjà ouverte garde le sien. Le changement est journalisé.
         */
        post: operations["addAdminPlanPrice"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/admin/shops/verifications": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Lister les vérifications de vendeurs
         * @description SUPPORT ou ADMIN. Les boutiques qui ont un compte de paiement, de la plus récemment changée à la plus ancienne ; filtre facultatif par état. Aucune pièce ni donnée de Jèko.
         */
        get: operations["listVerifications"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/admin/shops/{id}/verification/decision": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        /**
         * Confirmer le nouveau nom du vendeur ou retirer le badge
         * @description ADMIN seulement, avec une authentification de moins de 10 minutes et un motif de 3 à 500 caractères. CONFIRM_NAME exige le nom examiné et un compte actif ; il rétablit aussi un badge retiré. Chaque décision est journalisée en ajout seul.
         */
        post: operations["decideVerification"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/shops/{shopId}/verification": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Où en est la vérification du vendeur
         * @description Réservé au propriétaire. L'identité est vérifiée par Jèko à l'ouverture du paiement en ligne ; le détail d'un refus est dans le compte de paiement.
         */
        get: operations["verification"];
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
        AdOrderRequest: {
            ids?: string[];
            /** @enum {string} */
            kind?: "SLIDE" | "TILE";
        };
        AdRequest: {
            active?: boolean;
            body?: string;
            cta?: string;
            /** Format: date */
            endsOn?: string;
            /** @enum {string} */
            kind?: "SLIDE" | "TILE";
            /** Format: uuid */
            mediaId?: string;
            /** Format: uuid */
            targetId?: string;
            /** @enum {string} */
            targetType?: "COLLECTION" | "SALES" | "CATEGORY" | "PRODUCT";
            terms?: string;
            title?: string;
            /** @enum {string} */
            tone?: "DARK" | "LIGHT";
        };
        AdResponse: {
            active?: boolean;
            body?: string;
            cta?: string;
            /** Format: date */
            endsOn?: string;
            expired?: boolean;
            /** Format: uuid */
            id?: string;
            imageUrl?: string;
            /** @enum {string} */
            kind?: "SLIDE" | "TILE";
            /** Format: uuid */
            mediaId?: string;
            /** Format: uuid */
            targetId?: string;
            /** @enum {string} */
            targetType?: "COLLECTION" | "SALES" | "CATEGORY" | "PRODUCT";
            terms?: string;
            title?: string;
            /** @enum {string} */
            tone?: "DARK" | "LIGHT";
            /** Format: int64 */
            version?: number;
        };
        AdSettingsRequest: {
            /** Format: date-time */
            flashSaleEndsAt?: string;
            ticker?: string[];
        };
        AddDomainRequest: {
            /** @description Domaine acheté par le commerçant */
            host: string;
        };
        AdminOrderVolume: {
            currency: string;
            /**
             * Format: int64
             * @description Commandes passées
             */
            orders: number;
            /**
             * Format: int64
             * @description Commandes payées, ni annulées ni remboursées
             */
            paidOrders: number;
            /**
             * Format: int64
             * @description Total des commandes payées, unités mineures
             */
            volume: number;
        };
        AdminOverview: {
            /**
             * Format: date-time
             * @description Date du calcul
             */
            generatedAt: string;
            /**
             * Format: int64
             * @description Signalements à traiter
             */
            openReports: number;
            /** @description Sur les 30 derniers jours, par devise */
            orders: components["schemas"]["AdminOrderVolume"][];
            shops: components["schemas"]["AdminShopCount"][];
            subscriptions: components["schemas"]["AdminSubscriptionCount"][];
            /**
             * Format: int64
             * @description Noms de vendeur à confirmer
             */
            verificationsToReview: number;
        };
        AdminReport: {
            comment?: string;
            /** Format: date-time */
            createdAt: string;
            /** Format: date-time */
            decidedAt?: string;
            /** @description Motif de la dernière décision */
            decisionReason?: string;
            /** Format: uuid */
            id: string;
            matchedWord?: string;
            /** Format: uuid */
            productId?: string;
            /** @enum {string} */
            productModeration?: "ACTIVE" | "REMOVED";
            productName?: string;
            /** @enum {string} */
            reason: "PROHIBITED" | "COUNTERFEIT" | "FRAUD" | "DANGEROUS" | "OFFENSIVE" | "OTHER";
            /** Format: uuid */
            shopId: string;
            shopName?: string;
            shopSlug?: string;
            /** @enum {string} */
            source: "CUSTOMER" | "AUTO";
            /** @enum {string} */
            status: "OPEN" | "DISMISSED" | "UPHELD";
        };
        AdminReportPage: {
            items: components["schemas"]["AdminReport"][];
            /** Format: int32 */
            limit: number;
            /** Format: int32 */
            offset: number;
            /** Format: int64 */
            total: number;
        };
        AdminShopCount: {
            /** Format: int64 */
            count: number;
            /** @description Code ISO du pays */
            country: string;
            /** @description Statut de publication */
            status: string;
        };
        AdminSubscriptionCount: {
            /** Format: int64 */
            count: number;
            status: string;
        };
        AdsResponse: {
            ads?: components["schemas"]["AdResponse"][];
            /** Format: date-time */
            flashSaleEndsAt?: string;
            ticker?: string[];
        };
        AppearanceRequest: {
            /** @enum {string} */
            template?: "FASHION" | "GROCERY" | "GENERAL";
            theme?: components["schemas"]["ShopTheme"];
        };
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
            /** @description Commande, produit ou offre visés */
            target?: string;
        };
        AuditPage: {
            hasMore: boolean;
            /** @description Du plus récent au plus ancien */
            items: components["schemas"]["AuditEntry"][];
        };
        BlockedPhonePage: {
            items: components["schemas"]["BlockedPhoneResponse"][];
            /** Format: int32 */
            page: number;
            /** Format: int32 */
            size: number;
            /** Format: int64 */
            totalItems: number;
            /** Format: int32 */
            totalPages: number;
        };
        BlockedPhoneRequest: {
            phone: string;
        };
        BlockedPhoneResponse: {
            /** Format: date-time */
            createdAt: string;
            /** Format: uuid */
            id: string;
            phone: string;
        };
        BuyerAddress: {
            area: string;
            district: string;
            landmark?: string;
        };
        BuyerOrderPage: {
            items: components["schemas"]["BuyerOrderSummary"][];
            /** Format: int32 */
            page: number;
            /** Format: int32 */
            size: number;
            /** Format: int64 */
            totalItems: number;
            /** Format: int32 */
            totalPages: number;
        };
        BuyerOrderSummary: {
            /** Format: date-time */
            createdAt: string;
            currency: string;
            /** @enum {string} */
            deliveryMethod: "HOME" | "PICKUP";
            /** Format: uuid */
            id: string;
            /** Format: int32 */
            itemCount: number;
            number: string;
            /** Format: int64 */
            payableAmount: number;
            /** @enum {string} */
            status: "PENDING_PAYMENT" | "PAID" | "PREPARING" | "SHIPPED" | "DELIVERED" | "CANCELLED" | "REFUNDED";
        };
        CartLine: {
            /** Format: uuid */
            productId?: string;
            /** Format: int32 */
            quantity?: number;
            /** Format: int64 */
            seenPriceAmount?: number;
            /** Format: uuid */
            variantId?: string;
        };
        CartRequest: {
            lines?: components["schemas"]["CartLine"][];
        };
        CategoryResponse: {
            /** Format: uuid */
            id?: string;
            name?: string;
            /** Format: int32 */
            position?: number;
        };
        Change: {
            /** @enum {string} */
            actor: "CUSTOMER" | "MERCHANT" | "SYSTEM";
            /** Format: date-time */
            changedAt: string;
            /** @enum {string} */
            from?: "PENDING_PAYMENT" | "PAID" | "PREPARING" | "SHIPPED" | "DELIVERED" | "CANCELLED" | "REFUNDED";
            reason?: string;
            /** @enum {string} */
            to: "PENDING_PAYMENT" | "PAID" | "PREPARING" | "SHIPPED" | "DELIVERED" | "CANCELLED" | "REFUNDED";
        };
        CheckoutRequest: {
            /** Format: int64 */
            expectedGrossAmount?: number;
            planCode?: string;
        };
        CheckoutResponse: {
            /** Format: uuid */
            chargeId: string;
            currency: string;
            /** Format: int64 */
            feeAmount: number;
            /** Format: int64 */
            grossAmount: number;
            /** Format: date-time */
            paidAt?: string;
            paymentToken: string;
            /** Format: date-time */
            periodEnd: string;
            /** Format: date-time */
            periodStart: string;
            status: string;
        };
        ClosureRequest: {
            /** @description Nom exact de la boutique */
            name: string;
        };
        ClosureResponse: {
            /** Format: date-time */
            closedAt: string;
            /** @description L'argent est soldé et le compte de paiement fermé */
            paymentsSettled: boolean;
            /**
             * Format: date-time
             * @description Au plus tôt : identité du vendeur, médias et identité des clients effacés
             */
            purgeAt: string;
            /** @description Les données d'identité sont effacées */
            purged: boolean;
        };
        CommerceExport: {
            blockedPhones: components["schemas"]["ExportedBlockedPhone"][];
            customerFiles: components["schemas"]["ExportedCustomerFile"][];
            /** Format: date-time */
            exportedAt: string;
            orders: components["schemas"]["ExportedOrder"][];
            ownedShops: components["schemas"]["ExportedShop"][];
        };
        ConsentRevocationRequest: {
            /** @description false : retirer le consentement e-mail */
            email?: boolean;
            /** @description false : retirer le consentement SMS */
            sms?: boolean;
        };
        Contact: {
            address?: string;
            hours?: string;
            phone?: string;
        };
        Create: {
            name?: string;
        };
        CreateShopRequest: {
            /** @enum {string} */
            category: "FASHION_BEAUTY" | "FOOD" | "CRAFTS" | "ELECTRONICS" | "HOME" | "OTHER";
            /**
             * @description Code ISO 3166-1 alpha-2 ; définitif après la création
             * @example CI
             */
            country: string;
            /** @example Chez Awa */
            name: string;
            /** @example #0f766e */
            primaryColor?: string;
            /** @example chez-awa */
            slug: string;
            /** @enum {string} */
            template: "FASHION" | "GROCERY" | "GENERAL";
        };
        CustomDomainResponse: {
            /**
             * Format: date-time
             * @description Domaine en échec : date de désactivation
             */
            disabledFrom?: string;
            host: string;
            /** Format: uuid */
            id: string;
            /** Format: date-time */
            lastCheckedAt?: string;
            /** @description Propriété prouvée au dernier contrôle ; absent s'il n'y en a pas eu */
            ownershipVerified?: boolean;
            /** @description Adresse canonique de la boutique */
            primary: boolean;
            problems: ("TXT_MISSING" | "TXT_MISMATCH" | "TARGET_MISSING" | "TARGET_WRONG" | "TAKEN" | "RESOLVER_UNAVAILABLE")[];
            /** @description Adresse correcte au dernier contrôle ; absent s'il n'y en a pas eu */
            routingVerified?: boolean;
            /** @enum {string} */
            status: "PENDING" | "ACTIVE" | "FAILING" | "DISABLED";
            txtName: string;
            txtValue: string;
        };
        CustomerAddressResponse: {
            area: string;
            district: string;
            /** Format: uuid */
            id: string;
            landmark?: string;
            /** Format: date-time */
            lastUsedAt: string;
            /** Format: int32 */
            useCount: number;
        };
        CustomerDetail: {
            addresses: components["schemas"]["CustomerAddressResponse"][];
            customer: components["schemas"]["CustomerResponse"];
            orders: components["schemas"]["OrderSummary"][];
        };
        CustomerErasureResponse: {
            /** Format: int32 */
            addressesDeleted: number;
            /** Format: uuid */
            customerId: string;
            /** Format: date-time */
            erasedAt: string;
            /** Format: int32 */
            ordersKept: number;
        };
        CustomerExport: {
            addresses: components["schemas"]["CustomerAddressResponse"][];
            customer: components["schemas"]["CustomerResponse"];
            /** Format: date-time */
            exportedAt: string;
            orders: components["schemas"]["PlacedOrderResponse"][];
            /** Format: date-time */
            phoneBlockedAt?: string;
        };
        CustomerPage: {
            items: components["schemas"]["CustomerResponse"][];
            /** Format: int32 */
            page: number;
            /** Format: int32 */
            size: number;
            /** Format: int64 */
            totalItems: number;
            /** Format: int32 */
            totalPages: number;
        };
        CustomerRequest: {
            /** Format: email */
            email?: string;
            name?: string;
        };
        CustomerResponse: {
            /** Format: date-time */
            createdAt: string;
            currency: string;
            email?: string;
            /** Format: date-time */
            emailConsentChangedAt?: string;
            emailMarketingConsent: boolean;
            erased: boolean;
            /** Format: date-time */
            erasedAt?: string;
            /** Format: uuid */
            id: string;
            /** Format: date-time */
            lastOrderAt?: string;
            name?: string;
            /** Format: int32 */
            ordersCount: number;
            phone?: string;
            /** Format: date-time */
            smsConsentChangedAt?: string;
            smsConsentVersion?: string;
            smsMarketingConsent: boolean;
            /** Format: int64 */
            totalSpentAmount: number;
        };
        DashboardResponse: {
            currency: string;
            /** Format: date-time */
            generatedAt: string;
            lowStock: components["schemas"]["LowStock"];
            timeZone: string;
            toHandle: components["schemas"]["ToHandle"];
            today: components["schemas"]["Sales"];
            week: components["schemas"]["Sales"];
        };
        DeliveryOptionsRequest: {
            cashOnDelivery: boolean;
            /**
             * Format: int64
             * @example 30000
             */
            freeShippingFromAmount?: number;
            pickup: boolean;
        };
        DeliveryQuote: {
            area?: string;
            delay?: string;
            /** Format: int64 */
            feeAmount: number;
            free: boolean;
            /** @enum {string} */
            method: "HOME" | "PICKUP";
            zoneName?: string;
        };
        DeliveryResponse: {
            cashOnDelivery: boolean;
            /** Format: int64 */
            freeShippingFromAmount?: number;
            /** @description Frais des moyens de paiement en ligne ; le paiement à la livraison n'en a pas */
            onlinePayments: components["schemas"]["OnlineMethod"][];
            /** @description Moyens de paiement que la boutique accepte à la commande */
            paymentMethods: ("WAVE" | "CARD" | "CASH_ON_DELIVERY")[];
            pickup: boolean;
            /** @description Points de retrait proposés ; vide : le retrait se fait à la boutique */
            pickupPoints: components["schemas"]["PickupPointResponse"][];
            zones: components["schemas"]["Zone"][];
        };
        DomainsResponse: {
            /** @description Adresses A et AAAA d'un domaine sans CNAME */
            addresses: string[];
            /** @description L'offre comprend un domaine personnalisé */
            available: boolean;
            /** @description Cible du CNAME */
            cnameTarget: string;
            domains: components["schemas"]["CustomDomainResponse"][];
        };
        ExportedBlockedPhone: {
            /** Format: date-time */
            blockedAt: string;
            phone: string;
            /** Format: uuid */
            shopId: string;
            shopName?: string;
        };
        ExportedCustomerFile: {
            addresses: components["schemas"]["CustomerAddressResponse"][];
            customer: components["schemas"]["CustomerResponse"];
            /** Format: uuid */
            shopId: string;
            shopName?: string;
        };
        ExportedInvoice: {
            buyerEmail?: string;
            buyerName: string;
            buyerPhone?: string;
            currency: string;
            /** Format: date-time */
            issuedAt: string;
            number: string;
            /** Format: date-time */
            periodEnd?: string;
            /** Format: date-time */
            periodStart?: string;
            /** Format: int64 */
            totalAmount: number;
        };
        ExportedOrder: {
            detailsOmitted: boolean;
            order: components["schemas"]["PlacedOrderResponse"];
            /** Format: uuid */
            shopId: string;
            shopName?: string;
        };
        ExportedShop: {
            invoices: components["schemas"]["ExportedInvoice"][];
            profile: components["schemas"]["ExportedShopProfile"];
            subscription?: components["schemas"]["ExportedSubscription"];
        };
        ExportedShopProfile: {
            category: string;
            country: string;
            /** Format: date-time */
            createdAt: string;
            /** Format: uuid */
            id: string;
            /**
             * Format: date-time
             * @description Identité du vendeur vérifiée par Jèko ; aucune pièce n'est gardée
             */
            identityVerifiedAt?: string;
            legal?: components["schemas"]["SellerLegalInfo"];
            moderationStatus: string;
            name: string;
            /** Format: date-time */
            publishedAt?: string;
            slug: string;
            status: string;
        };
        ExportedSubscription: {
            /** Format: date-time */
            currentPeriodEnd?: string;
            /** Format: date-time */
            currentPeriodStart?: string;
            planCode: string;
            status: string;
            /** Format: date-time */
            trialEndsAt?: string;
        };
        ImportReport: {
            categoriesCreated?: string[];
            /** Format: int32 */
            created?: number;
            dryRun?: boolean;
            /** Format: int32 */
            failed?: number;
            lines?: components["schemas"]["Line"][];
            /** Format: int32 */
            skipped?: number;
            /** Format: int32 */
            totalLines?: number;
            /** Format: int32 */
            unchanged?: number;
            /** Format: int32 */
            updated?: number;
        };
        InvoiceSummary: {
            currency: string;
            /** Format: uuid */
            id: string;
            /** Format: date-time */
            issuedAt: string;
            number: string;
            pdfAvailable: boolean;
            /** Format: date-time */
            periodEnd: string;
            /** Format: date-time */
            periodStart: string;
            /** Format: int64 */
            totalAmount: number;
        };
        Issue: {
            code?: string;
            column?: string;
            message?: string;
        };
        Line: {
            errors?: components["schemas"]["Issue"][];
            /** Format: int32 */
            line?: number;
            sku?: string;
            /** @enum {string} */
            status?: "CREATED" | "UPDATED" | "UNCHANGED" | "ERROR" | "SKIPPED";
            warnings?: components["schemas"]["Issue"][];
        };
        LowStock: {
            items: components["schemas"]["LowStockProduct"][];
            /** Format: int64 */
            total: number;
        };
        LowStockProduct: {
            /** Format: uuid */
            id: string;
            name: string;
            /** Format: int32 */
            stockQuantity: number;
            /** Format: int32 */
            threshold: number;
        };
        ManualPeriodRequest: {
            /** Format: int64 */
            amount?: number;
            note?: string;
        };
        ManualPeriodResponse: {
            /** Format: date-time */
            currentPeriodEnd?: string;
            /** Format: date-time */
            currentPeriodStart?: string;
            /** @enum {string} */
            status?: "TRIALING" | "TRIAL_ENDED" | "ACTIVE" | "PAST_DUE" | "PAUSED" | "CLOSED";
        };
        MediaResponse: {
            failureReason?: string;
            /** Format: int32 */
            height?: number;
            /** Format: uuid */
            id?: string;
            sizes?: components["schemas"]["Size"][];
            srcset?: string;
            /** @enum {string} */
            status?: "PENDING_UPLOAD" | "PROCESSING" | "READY" | "FAILED";
            /** Format: int32 */
            width?: number;
        };
        ModerationEntry: {
            /** @enum {string} */
            action: "SUSPEND" | "BAN" | "REACTIVATE";
            /**
             * Format: uuid
             * @description Identifiant interne du compte de l'équipe
             */
            actorAccountId: string;
            /** Format: date-time */
            createdAt: string;
            /** Format: uuid */
            id: string;
            /** @enum {string} */
            newStatus: "ACTIVE" | "SUSPENDED" | "BANNED";
            /** @enum {string} */
            previousStatus: "ACTIVE" | "SUSPENDED" | "BANNED";
            reason: string;
        };
        ModerationRequest: {
            /** @enum {string} */
            action: "SUSPEND" | "BAN" | "REACTIVATE";
            /** @description 3 à 500 caractères, sans donnée personnelle */
            reason: string;
        };
        OnlineMethod: {
            /** Format: int32 */
            collectionRateBps: number;
            /** Format: int64 */
            maxAmount: number;
            /** @enum {string} */
            method: "WAVE" | "CARD" | "CASH_ON_DELIVERY";
            /** Format: int64 */
            minAmount: number;
            /** Format: int32 */
            payoutRateBps: number;
        };
        OpenCharge: {
            currency: string;
            /** Format: int64 */
            feeAmount: number;
            /** Format: int64 */
            grossAmount: number;
            /** Format: uuid */
            id: string;
            /** Format: date-time */
            periodEnd: string;
            /** Format: date-time */
            periodStart: string;
        };
        OrderBuyerRequest: {
            name: string;
            phone: string;
        };
        OrderDeliveryRequest: {
            area?: string;
            district?: string;
            /** @description Repère pour le livreur */
            landmark?: string;
            /** @enum {string} */
            method: "HOME" | "PICKUP";
            /**
             * Format: uuid
             * @description Point de retrait choisi, obligatoire s'il y en a plusieurs
             */
            pickupPointId?: string;
        };
        OrderDetail: {
            /** Format: uuid */
            blockedPhoneId?: string;
            /** Format: date-time */
            createdAt: string;
            currency: string;
            customer: components["schemas"]["PlacedOrderBuyer"];
            delivery: components["schemas"]["PlacedOrderDelivery"];
            /** Format: int64 */
            deliveryAmount: number;
            /** Format: int64 */
            discountAmount: number;
            history: components["schemas"]["Change"][];
            /** Format: uuid */
            id: string;
            lines: components["schemas"]["PlacedOrderLine"][];
            nextStatuses: ("PENDING_PAYMENT" | "PAID" | "PREPARING" | "SHIPPED" | "DELIVERED" | "CANCELLED" | "REFUNDED")[];
            number: string;
            /** @enum {string} */
            paymentMethod: "WAVE" | "CARD" | "CASH_ON_DELIVERY";
            promoCode?: string;
            /** @enum {string} */
            status: "PENDING_PAYMENT" | "PAID" | "PREPARING" | "SHIPPED" | "DELIVERED" | "CANCELLED" | "REFUNDED";
            /** Format: int64 */
            subtotalAmount: number;
            /** Format: int64 */
            totalAmount: number;
        };
        OrderItemRequest: {
            /** Format: uuid */
            productId: string;
            /** Format: int32 */
            quantity: number;
            /** Format: int64 */
            seenPriceAmount: number;
            /** Format: uuid */
            variantId?: string;
        };
        OrderPage: {
            items: components["schemas"]["OrderSummary"][];
            /** Format: int32 */
            page: number;
            /** Format: int32 */
            size: number;
            /** Format: int64 */
            totalItems: number;
            /** Format: int32 */
            totalPages: number;
        };
        OrderStatusRequest: {
            /** @enum {string} */
            status: "PENDING_PAYMENT" | "PAID" | "PREPARING" | "SHIPPED" | "DELIVERED" | "CANCELLED" | "REFUNDED";
        };
        OrderSummary: {
            /** Format: date-time */
            createdAt: string;
            currency: string;
            customerName?: string;
            customerPhone: string;
            /** Format: int64 */
            discountAmount: number;
            /** Format: uuid */
            id: string;
            /** Format: int32 */
            itemCount: number;
            number: string;
            /** @enum {string} */
            paymentMethod: "WAVE" | "CARD" | "CASH_ON_DELIVERY";
            promoCode?: string;
            /** @enum {string} */
            status: "PENDING_PAYMENT" | "PAID" | "PREPARING" | "SHIPPED" | "DELIVERED" | "CANCELLED" | "REFUNDED";
            /** Format: int64 */
            totalAmount: number;
        };
        PaymentQuote: {
            /** Format: int64 */
            feeAmount: number;
            /** @enum {string} */
            method: "WAVE" | "CARD" | "CASH_ON_DELIVERY";
            /** Format: int64 */
            payableAmount: number;
        };
        PaymentRates: {
            /** Format: int64 */
            abandoned: number;
            /** Format: int64 */
            paid: number;
            /** Format: int64 */
            paidRateBps?: number;
            /** Format: int64 */
            pending: number;
        };
        PickupPointRequest: {
            active?: boolean;
            address: string;
            area?: string;
            hours?: string;
            name: string;
            phone?: string;
        };
        PickupPointResponse: {
            active: boolean;
            address: string;
            area?: string;
            hours?: string;
            /** Format: uuid */
            id: string;
            name: string;
            phone?: string;
        };
        PlaceOrderRequest: {
            /** Format: uuid */
            cartId: string;
            customer: components["schemas"]["OrderBuyerRequest"];
            delivery: components["schemas"]["OrderDeliveryRequest"];
            /** Format: int64 */
            expectedPayableAmount: number;
            lines: components["schemas"]["OrderItemRequest"][];
            /** @enum {string} */
            paymentMethod: "WAVE" | "CARD" | "CASH_ON_DELIVERY";
            promoCode?: string;
            shopSlug: string;
            smsConsentVersion?: string;
            smsMarketingConsent?: boolean;
        };
        PlacedOrderBuyer: {
            name: string;
            phone: string;
        };
        PlacedOrderDelivery: {
            area?: string;
            delay?: string;
            district?: string;
            /** Format: int64 */
            feeAmount: number;
            free: boolean;
            landmark?: string;
            /** @enum {string} */
            method: "HOME" | "PICKUP";
            pickupAddress?: string;
            pickupName?: string;
            zoneName?: string;
        };
        PlacedOrderLine: {
            name: string;
            /** Format: uuid */
            productId: string;
            /** Format: int32 */
            quantity: number;
            /** Format: int64 */
            totalAmount: number;
            /** Format: int64 */
            unitPriceAmount: number;
            /** Format: uuid */
            variantId?: string;
            variantLabel?: string;
        };
        PlacedOrderResponse: {
            /** Format: date-time */
            createdAt: string;
            currency: string;
            customer: components["schemas"]["PlacedOrderBuyer"];
            delivery: components["schemas"]["PlacedOrderDelivery"];
            /** Format: int64 */
            deliveryAmount: number;
            /** Format: int64 */
            discountAmount: number;
            /** Format: uuid */
            id: string;
            lines: components["schemas"]["PlacedOrderLine"][];
            /** @enum {string} */
            nextAction: "NONE" | "PAY";
            number: string;
            /** Format: int64 */
            payableAmount: number;
            /** Format: int64 */
            paymentFeeAmount: number;
            /** @enum {string} */
            paymentMethod: "WAVE" | "CARD" | "CASH_ON_DELIVERY";
            paymentToken?: string;
            promoCode?: string;
            /** @enum {string} */
            status: "PENDING_PAYMENT" | "PAID" | "PREPARING" | "SHIPPED" | "DELIVERED" | "CANCELLED" | "REFUNDED";
            /** Format: int64 */
            subtotalAmount: number;
            /** Format: int64 */
            totalAmount: number;
            trackingToken?: string;
        };
        PricedCart: {
            /** Format: uuid */
            cartId?: string;
            currency?: string;
            delivery?: components["schemas"]["DeliveryQuote"];
            discount?: components["schemas"]["PromoDiscount"];
            /** Format: int64 */
            discountAmount?: number;
            /** Format: int32 */
            itemCount?: number;
            lines?: components["schemas"]["PricedLine"][];
            /** Format: int64 */
            payableAmount?: number;
            paymentOptions?: components["schemas"]["PaymentQuote"][];
            promoProblem?: components["schemas"]["PromoProblem"];
            ready?: boolean;
            /** Format: int64 */
            totalAmount?: number;
        };
        PricedLine: {
            /** Format: int32 */
            available?: number;
            imageUrl?: string;
            name?: string;
            /** Format: int64 */
            previousPriceAmount?: number;
            /** Format: uuid */
            productId?: string;
            /** Format: int32 */
            quantity?: number;
            /** @enum {string} */
            status?: "OK" | "PRICE_CHANGED" | "INSUFFICIENT_STOCK" | "UNAVAILABLE";
            /** Format: int64 */
            totalAmount?: number;
            /** Format: int64 */
            unitPriceAmount?: number;
            /** Format: uuid */
            variantId?: string;
            variantLabel?: string;
        };
        Pricing: {
            /** Format: int64 */
            amount: number;
            currency: string;
            /** Format: int64 */
            feeAmount: number;
            /** Format: int64 */
            grossAmount: number;
        };
        ProductImage: {
            /** Format: uuid */
            mediaId?: string;
            srcset?: string;
            url?: string;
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
        ProductReportRequest: {
            /** @description 300 caractères au plus, sans donnée personnelle */
            comment?: string;
            /**
             * Format: uuid
             * @description Produit visé ; absent : la boutique
             */
            productId?: string;
            /** @enum {string} */
            reason: "PROHIBITED" | "COUNTERFEIT" | "FRAUD" | "DANGEROUS" | "OFFENSIVE" | "OTHER";
        };
        ProductRequest: {
            attributes?: {
                [key: string]: string;
            };
            /** Format: uuid */
            categoryId?: string;
            /**
             * Format: int64
             * @example 18000
             */
            compareAtAmount?: number;
            /**
             * @deprecated
             * @description Ignoré : la devise vient du pays de la boutique.
             */
            currency?: string;
            description?: string;
            images?: components["schemas"]["ProductImage"][];
            /** Format: int32 */
            lowStockThreshold?: number;
            /** @example Robe en wax */
            name: string;
            /**
             * Format: int64
             * @example 15000
             */
            priceAmount: number;
            /** @enum {string} */
            status?: "DRAFT" | "ACTIVE" | "ARCHIVED";
            /** Format: int32 */
            stockQuantity?: number;
            variants?: components["schemas"]["VariantRequest"][];
            /** Format: int64 */
            version?: number;
        };
        ProductResponse: {
            attributes?: {
                [key: string]: string;
            };
            /** Format: uuid */
            categoryId?: string;
            /** Format: int64 */
            compareAtAmount?: number;
            /** Format: date-time */
            createdAt?: string;
            currency?: string;
            description?: string;
            /** Format: uuid */
            id?: string;
            images?: components["schemas"]["ProductImage"][];
            lowStock?: boolean;
            /** Format: int32 */
            lowStockThreshold?: number;
            /** Format: date-time */
            moderatedAt?: string;
            moderationReason?: string;
            /** @enum {string} */
            moderationStatus?: "ACTIVE" | "REMOVED";
            name?: string;
            /** Format: int64 */
            priceAmount?: number;
            sku?: string;
            /** @enum {string} */
            status?: "DRAFT" | "ACTIVE" | "ARCHIVED";
            /** Format: int32 */
            stockQuantity?: number;
            /** Format: date-time */
            updatedAt?: string;
            variants?: components["schemas"]["Variant"][];
            /** Format: int64 */
            version?: number;
        };
        PromoCodeRequest: {
            /** @description Actif dès la création ; true par défaut */
            active?: boolean;
            /** Format: int64 */
            amountOff?: number;
            code?: string;
            /** Format: date-time */
            endsAt?: string;
            /** @enum {string} */
            kind?: "PERCENT" | "FIXED";
            /** Format: int64 */
            maxDiscountAmount?: number;
            /** Format: int32 */
            maxUses?: number;
            /** Format: int32 */
            maxUsesPerCustomer?: number;
            /** Format: int64 */
            minOrderAmount?: number;
            /** Format: int32 */
            percentOff?: number;
            /** Format: date-time */
            startsAt?: string;
        };
        PromoCodeResponse: {
            active: boolean;
            /** Format: int64 */
            amountOff?: number;
            code: string;
            /** Format: date-time */
            createdAt: string;
            currency: string;
            /** Format: date-time */
            endsAt?: string;
            /** Format: uuid */
            id: string;
            /** @enum {string} */
            kind: "PERCENT" | "FIXED";
            /** Format: int64 */
            maxDiscountAmount?: number;
            /** Format: int32 */
            maxUses?: number;
            /** Format: int32 */
            maxUsesPerCustomer?: number;
            /** Format: int64 */
            minOrderAmount: number;
            /** Format: int32 */
            percentOff?: number;
            /** Format: date-time */
            startsAt: string;
            /** @enum {string} */
            status: "ACTIVE" | "SCHEDULED" | "EXPIRED" | "INACTIVE";
            /** Format: int32 */
            usedCount: number;
            /** Format: int64 */
            version: number;
        };
        PromoDiscount: {
            /** Format: int64 */
            amountOff?: number;
            code: string;
            /** @enum {string} */
            kind: "PERCENT" | "FIXED";
            /** Format: int32 */
            percentOff?: number;
        };
        PromoProblem: {
            /** Format: int64 */
            minOrderAmount?: number;
            /** @enum {string} */
            reason?: "invalid" | "not-started" | "expired" | "min-not-reached" | "exhausted" | "customer-limit";
        };
        PublicAd: {
            body?: string;
            cta?: string;
            /** Format: date */
            endsOn?: string;
            /** Format: uuid */
            id?: string;
            imageUrl?: string;
            srcset?: string;
            /** Format: uuid */
            targetId?: string;
            /** @enum {string} */
            targetType?: "COLLECTION" | "SALES" | "CATEGORY" | "PRODUCT";
            terms?: string;
            title?: string;
            /** @enum {string} */
            tone?: "DARK" | "LIGHT";
        };
        PublicAdsResponse: {
            /** Format: date-time */
            flashSaleEndsAt?: string;
            slides?: components["schemas"]["PublicAd"][];
            ticker?: string[];
            tiles?: components["schemas"]["PublicAd"][];
            timeZone?: string;
        };
        PublicDomainResponse: {
            /** @description Domaine principal ; absent : la vitrine renvoie vers le sous-domaine */
            primaryHost?: string;
            slug: string;
        };
        PublicPlan: {
            /** Format: int64 */
            amount?: number;
            available: boolean;
            code: string;
            currency: string;
            /** Format: int64 */
            feeAmount?: number;
            /** Format: int64 */
            grossAmount?: number;
            /** Format: int32 */
            maxProducts: number;
            /** Format: int32 */
            maxStaff?: number;
            name: string;
            /** Format: int32 */
            periodMonths: number;
        };
        PublicProduct: {
            /** Format: uuid */
            categoryId?: string;
            /** Format: int64 */
            compareAtAmount?: number;
            currency?: string;
            description?: string;
            /** Format: uuid */
            id?: string;
            images?: components["schemas"]["ProductImage"][];
            inStock?: boolean;
            lowStock?: boolean;
            name?: string;
            options?: {
                [key: string]: string[];
            };
            /** Format: int64 */
            priceAmount?: number;
        };
        PublicProductDetail: {
            attributes?: {
                [key: string]: string;
            };
            product?: components["schemas"]["PublicProduct"];
            variants?: components["schemas"]["PublicVariant"][];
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
        PublicShopResponse: {
            country?: string;
            currency?: string;
            /** Format: uuid */
            id?: string;
            identityVerified?: boolean;
            locale?: string;
            name?: string;
            paused?: boolean;
            primaryHost?: string;
            published?: boolean;
            sellerName?: string;
            slug?: string;
            /** @enum {string} */
            status?: "DRAFT" | "PUBLISHED" | "SUSPENDED" | "CLOSED";
            /** @enum {string} */
            template?: "FASHION" | "GROCERY" | "GENERAL";
            theme?: components["schemas"]["ShopTheme"];
        };
        PublicVariant: {
            /** Format: uuid */
            id?: string;
            inStock?: boolean;
            options?: {
                [key: string]: string;
            };
            /** Format: int64 */
            priceAmount?: number;
        };
        Quotas: {
            /** Format: int32 */
            maxStaff?: number;
            products: components["schemas"]["Usage"];
        };
        /** @enum {string} */
        Reason: "INVALID" | "RESERVED" | "TAKEN";
        RefundRequest: {
            /**
             * Format: int64
             * @description Obligatoire pour DECLARED_BY_MERCHANT, absent sinon
             */
            amount?: number | null;
            /**
             * Format: date
             * @description Obligatoire pour DECLARED_BY_MERCHANT, absent sinon
             */
            declaredOn?: string | null;
            /** @enum {string} */
            mode: "TRANSFER_FROM_STORE" | "DECLARED_BY_MERCHANT";
        };
        RenewalCheckoutRequest: {
            /** Format: int64 */
            expectedGrossAmount?: number;
        };
        RenewalPage: {
            currency?: string;
            /** Format: int64 */
            feeAmount?: number;
            /** Format: int64 */
            grossAmount?: number;
            paymentAvailable: boolean;
            /** Format: date-time */
            periodEnd: string;
            /** Format: date-time */
            periodStart: string;
            planName: string;
        };
        ReopeningRequest: {
            /** @description 3 à 500 caractères, sans donnée personnelle */
            reason: string;
        };
        ReopeningResponse: {
            /** @description Le compte de paiement avait déjà été fermé : le paiement en ligne n'est pas rétabli */
            paymentAccountClosed: boolean;
        };
        ReportDecisionRequest: {
            /** @enum {string} */
            decision: "DISMISS" | "UPHOLD";
            /** @description 3 à 500 caractères, sans donnée personnelle ; montré au commerçant au retrait */
            reason: string;
        };
        ReportReasonRequest: {
            /** @description 3 à 500 caractères */
            reason: string;
        };
        Sales: {
            /** Format: int64 */
            orderCount: number;
            /** Format: int64 */
            revenue: number;
            /** Format: date-time */
            since: string;
        };
        SalesPoint: {
            /** Format: int64 */
            orderCount: number;
            /** Format: int64 */
            revenue: number;
            /** Format: date */
            start: string;
        };
        SalesTotals: {
            /** Format: int64 */
            averageBasket: number;
            /** Format: int64 */
            orderCount: number;
            /** Format: int64 */
            revenue: number;
        };
        SearchFacets: {
            /** Format: int64 */
            maxPrice?: number | null;
            /** Format: int64 */
            minPrice?: number | null;
            options?: {
                [key: string]: string[];
            };
        };
        SearchHit: {
            descriptionParts?: components["schemas"]["TextPart"][] | null;
            nameParts?: components["schemas"]["TextPart"][] | null;
            product?: components["schemas"]["PublicProduct"];
        };
        SearchPage: {
            items?: components["schemas"]["SearchHit"][];
            nextCursor?: string | null;
            sort?: string;
            /** Format: int64 */
            totalItems?: number | null;
        };
        SellerLegalInfo: {
            /** @example Cocody Riviera 2, Abidjan */
            address: string;
            /** @example awa@example.com */
            email: string;
            /** @example +2250712345678 */
            phone: string;
            /** @example CI-ABJ-2024-B-12345 */
            rccm?: string;
            /** @example Awa Koné */
            sellerName: string;
            shareCapital?: string;
            taxesIncluded?: boolean;
            taxpayerNumber?: string;
        };
        ShopContacts: {
            address: string;
            email: string;
            phone: string;
            sellerName: string;
        };
        ShopDetail: {
            /** @enum {string} */
            category: "FASHION_BEAUTY" | "FOOD" | "CRAFTS" | "ELECTRONICS" | "HOME" | "OTHER";
            /** @description Contacts publiés par la boutique en ligne ; absents si elle ne l'est pas */
            contacts?: components["schemas"]["ShopContacts"];
            /** @description Du plus récent au plus ancien */
            history: components["schemas"]["ModerationEntry"][];
            /** @description Motif de la dernière décision */
            moderationReason?: string;
            /**
             * Format: uuid
             * @description Identifiant interne du compte propriétaire
             */
            ownerAccountId: string;
            /** Format: date-time */
            publishedAt?: string;
            summary: components["schemas"]["ShopSummary"];
            /** @enum {string} */
            template: "FASHION" | "GROCERY" | "GENERAL";
        };
        ShopPage: {
            items: components["schemas"]["ShopSummary"][];
            /** Format: int32 */
            limit: number;
            /** Format: int32 */
            offset: number;
            /**
             * Format: int64
             * @description Total des boutiques qui correspondent
             */
            total: number;
        };
        ShopResponse: {
            /** @enum {string} */
            category?: "FASHION_BEAUTY" | "FOOD" | "CRAFTS" | "ELECTRONICS" | "HOME" | "OTHER";
            country?: string;
            /** Format: date-time */
            createdAt?: string;
            currency?: string;
            /** Format: uuid */
            id?: string;
            legalComplete?: boolean;
            locale?: string;
            /** @enum {string} */
            moderation?: "ACTIVE" | "SUSPENDED" | "BANNED";
            name?: string;
            paused?: boolean;
            /** Format: date-time */
            publishedAt?: string;
            slug?: string;
            /** @enum {string} */
            status?: "DRAFT" | "PUBLISHED" | "SUSPENDED" | "CLOSED";
            /** @enum {string} */
            template?: "FASHION" | "GROCERY" | "GENERAL";
            theme?: components["schemas"]["ShopTheme"];
        };
        ShopSummary: {
            /** @description Code ISO du pays */
            country: string;
            /** Format: date-time */
            createdAt: string;
            /** Format: uuid */
            id: string;
            /**
             * Format: date-time
             * @description Date de la dernière décision de modération
             */
            moderatedAt?: string;
            /** @enum {string} */
            moderation: "ACTIVE" | "SUSPENDED" | "BANNED";
            name: string;
            /** @description En pause pour impayé */
            paused: boolean;
            slug: string;
            /** @enum {string} */
            status: "DRAFT" | "PUBLISHED" | "SUSPENDED" | "CLOSED";
        };
        ShopTheme: {
            about?: string;
            bannerUrl?: string;
            contact?: components["schemas"]["Contact"];
            logoUrl?: string;
            primaryColor?: string;
            /** Format: int32 */
            revision?: number;
            tagline?: string;
        };
        Size: {
            /** Format: uri */
            url?: string;
            /** Format: int32 */
            width?: number;
        };
        SlugAvailability: {
            available?: boolean;
            reason?: components["schemas"]["Reason"];
            slug?: string;
        };
        SmsSubscribers: {
            /** Format: int64 */
            count: number;
        };
        SmsSubscription: {
            shopName?: string;
            subscribed: boolean;
        };
        StatsResponse: {
            byStatus: components["schemas"]["StatusShare"][];
            currency: string;
            /** Format: date */
            from: string;
            /** Format: date-time */
            generatedAt: string;
            granularity: string;
            lowStock: components["schemas"]["LowStock"];
            onlinePayments: components["schemas"]["PaymentRates"];
            /** Format: int64 */
            orderCountChangeBps?: number;
            /** Format: date */
            previousFrom: string;
            /** Format: date */
            previousTo: string;
            previousTotals: components["schemas"]["SalesTotals"];
            /** Format: int64 */
            revenueChangeBps?: number;
            series: components["schemas"]["SalesPoint"][];
            timeZone: string;
            /** Format: date */
            to: string;
            topProducts: components["schemas"]["TopProduct"][];
            totals: components["schemas"]["SalesTotals"];
        };
        StatusShare: {
            /** Format: int64 */
            count: number;
            /** @enum {string} */
            status: "PENDING_PAYMENT" | "PAID" | "PREPARING" | "SHIPPED" | "DELIVERED" | "CANCELLED" | "REFUNDED";
        };
        SubscriptionResponse: {
            /** Format: date-time */
            currentPeriodEnd?: string;
            /** Format: date-time */
            currentPeriodStart?: string;
            /** Format: date-time */
            graceEndsAt?: string;
            openCharge?: components["schemas"]["OpenCharge"];
            /** Format: date-time */
            pausedAt?: string;
            paymentAvailable: boolean;
            planCode: string;
            planName: string;
            pricing?: components["schemas"]["Pricing"];
            publishable: boolean;
            quotas: components["schemas"]["Quotas"];
            /** @enum {string} */
            status: "TRIALING" | "TRIAL_ENDED" | "ACTIVE" | "PAST_DUE" | "PAUSED" | "CLOSED";
            teamIncluded: boolean;
            /** Format: date-time */
            trialEndsAt?: string;
            upcomingPrice?: components["schemas"]["UpcomingPrice"];
        };
        Suggestion: {
            name?: string;
            /** Format: uuid */
            productId?: string;
        };
        SuggestionList: {
            suggestions?: components["schemas"]["Suggestion"][];
        };
        SupportOrderChange: {
            /** @enum {string} */
            actor: "CUSTOMER" | "MERCHANT" | "SYSTEM";
            /** Format: date-time */
            changedAt: string;
            /** @enum {string} */
            from?: "PENDING_PAYMENT" | "PAID" | "PREPARING" | "SHIPPED" | "DELIVERED" | "CANCELLED" | "REFUNDED";
            /** @enum {string} */
            to: "PENDING_PAYMENT" | "PAID" | "PREPARING" | "SHIPPED" | "DELIVERED" | "CANCELLED" | "REFUNDED";
        };
        SupportOrderDetail: {
            /** Format: int64 */
            deliveryAmount: number;
            /** @description Commune de livraison à domicile */
            deliveryArea?: string;
            /** @enum {string} */
            deliveryMethod?: "HOME" | "PICKUP";
            /** Format: int64 */
            discountAmount: number;
            history: components["schemas"]["SupportOrderChange"][];
            lines: components["schemas"]["SupportOrderLine"][];
            /** Format: int64 */
            subtotalAmount: number;
            summary: components["schemas"]["SupportOrderSummary"];
        };
        SupportOrderLine: {
            productName: string;
            /** Format: int32 */
            quantity: number;
            /** Format: int64 */
            unitPriceAmount: number;
            variantLabel?: string;
        };
        SupportOrderList: {
            /** @description Les plus récentes d'abord, 50 au plus */
            items: components["schemas"]["SupportOrderSummary"][];
        };
        SupportOrderSearch: {
            /** @description Numéro de commande, avec shopId */
            number?: string;
            /** @description Numéro de téléphone complet du client, sans number */
            phone?: string;
            /**
             * Format: uuid
             * @description Limite la recherche à une boutique ; obligatoire avec number
             */
            shopId?: string;
        };
        SupportOrderSummary: {
            /** Format: date-time */
            createdAt: string;
            currency: string;
            customerName?: string;
            /** Format: uuid */
            id: string;
            /** @description Masqué ; absent si le client a été effacé */
            maskedPhone?: string;
            number: string;
            /** @enum {string} */
            paymentMethod: "WAVE" | "CARD" | "CASH_ON_DELIVERY";
            /** Format: uuid */
            shopId: string;
            shopName?: string;
            /** @enum {string} */
            status: "PENDING_PAYMENT" | "PAID" | "PREPARING" | "SHIPPED" | "DELIVERED" | "CANCELLED" | "REFUNDED";
            /** Format: int64 */
            totalAmount: number;
        };
        TeamInvitationRequest: {
            displayName: string;
            email?: string;
            phone?: string;
            /** @enum {string} */
            profile?: "SELLER" | "ORDER_PREPARER" | "MANAGER";
        };
        TeamInvitationSent: {
            emailed: boolean;
            /** Format: date-time */
            expiresAt: string;
            /** Format: uuid */
            invitationId: string;
            link: string;
        };
        TextPart: {
            match?: boolean;
            text?: string;
        };
        ToHandle: {
            /** Format: int64 */
            awaitingCashOnDelivery: number;
            /** Format: int64 */
            paid: number;
            /** Format: int64 */
            preparing: number;
            /** Format: int64 */
            total: number;
        };
        TopProduct: {
            /** Format: uuid */
            id: string;
            name: string;
            /** Format: int64 */
            quantity: number;
            /** Format: int64 */
            revenue: number;
        };
        TrackingItem: {
            name: string;
            /** Format: int32 */
            quantity: number;
            variantLabel?: string;
        };
        TrackingStep: {
            /** Format: date-time */
            at: string;
            /** @enum {string} */
            status: "PENDING_PAYMENT" | "PAID" | "PREPARING" | "SHIPPED" | "DELIVERED" | "CANCELLED" | "REFUNDED";
        };
        TrackingView: {
            currency: string;
            /** @enum {string} */
            deliveryMethod: "HOME" | "PICKUP";
            history: components["schemas"]["TrackingStep"][];
            /** Format: int32 */
            itemCount: number;
            items: components["schemas"]["TrackingItem"][];
            number: string;
            pickupAddress?: string;
            pickupName?: string;
            shopName?: string;
            shopSlug?: string;
            smsStopToken?: string;
            /** @enum {string} */
            status: "PENDING_PAYMENT" | "PAID" | "PREPARING" | "SHIPPED" | "DELIVERED" | "CANCELLED" | "REFUNDED";
            /** Format: int64 */
            totalAmount: number;
        };
        UploadRequest: {
            contentType?: string;
            /** Format: int64 */
            sizeBytes?: number;
        };
        UploadResponse: {
            /** Format: date-time */
            expiresAt?: string;
            headers?: {
                [key: string]: string;
            };
            /** Format: uuid */
            mediaId?: string;
            /** Format: uri */
            uploadUrl?: string;
        };
        Usage: {
            /** Format: int32 */
            max: number;
            /** Format: int64 */
            used: number;
        };
        Variant: {
            /** Format: uuid */
            id?: string;
            options?: {
                [key: string]: string;
            };
            /** Format: int64 */
            priceAmount?: number;
            sku?: string;
            /** Format: int32 */
            stockQuantity?: number;
        };
        VariantRequest: {
            /** Format: uuid */
            id?: string;
            /**
             * @example {
             *       "Couleur": "Rouge",
             *       "Taille": "M"
             *     }
             */
            options?: {
                [key: string]: string;
            };
            /** Format: int64 */
            priceAmount?: number;
            sku?: string;
            /** Format: int32 */
            stockQuantity?: number;
        };
        Zone: {
            areas: string[];
            delay: string;
            /** Format: int64 */
            feeAmount: number;
            /** Format: uuid */
            id: string;
            name: string;
        };
        ZoneRequest: {
            /**
             * @example [
             *       "Koumassi",
             *       "Port-Bouët"
             *     ]
             */
            areas: string[];
            /** @example 24 h */
            delay: string;
            /**
             * Format: int64
             * @example 1500
             */
            feeAmount: number;
            /** @example Abidjan sud */
            name: string;
        };
        AdminAvailabilityRequest: {
            active?: boolean;
            /** @description 3 à 500 caractères */
            reason?: string;
        };
        AdminPlan: {
            /** @description Proposée à la vente */
            active: boolean;
            code: string;
            /** @description Fonctions incluses, triées */
            features: string[];
            /** Format: int32 */
            maxProducts: number;
            /**
             * Format: int32
             * @description Absent : pas de plafond
             */
            maxStaff?: number;
            name: string;
            /** Format: int32 */
            periodMonths: number;
            /** @description Prix en vigueur et à venir */
            prices: components["schemas"]["AdminPlanPrice"][];
        };
        AdminPlanCurrency: {
            code: string;
            /**
             * Format: int32
             * @description Nombre de décimales
             */
            exponent: number;
        };
        AdminPlanList: {
            /** @description Devises où un prix peut être fixé */
            currencies: components["schemas"]["AdminPlanCurrency"][];
            /**
             * Format: int32
             * @description Préavis d'un changement de prix, en jours
             */
            noticeDays: number;
            plans: components["schemas"]["AdminPlan"][];
            /**
             * Format: int32
             * @description Durée de l'essai gratuit, en jours
             */
            trialDays: number;
        };
        AdminPlanPrice: {
            /** Format: int64 */
            amount: number;
            currency: string;
            /** @description Pas encore en vigueur */
            upcoming: boolean;
            /** Format: date-time */
            validFrom: string;
        };
        AdminPriceRequest: {
            /** Format: int64 */
            amount?: number;
            currency?: string;
            /** @description 3 à 500 caractères */
            reason?: string;
            /**
             * Format: date-time
             * @description Absent seulement pour le premier prix d'une devise : il s'applique tout de suite
             */
            validFrom?: string;
        };
        DecisionRequest: {
            /** @enum {string} */
            decision: "CONFIRM_NAME" | "WITHDRAW";
            /** @description 3 à 500 caractères, sans donnée personnelle */
            reason: string;
            /** @description Nom examiné ; exigé pour CONFIRM_NAME, qui est refusé s'il a changé entre-temps */
            sellerName?: string;
        };
        UpcomingPrice: {
            /** Format: int64 */
            amount: number;
            currency: string;
            /** Format: date-time */
            validFrom: string;
        };
        VerificationEntry: {
            /**
             * Format: date-time
             * @description Dernier changement de statut
             */
            changedAt: string;
            /** @description Code ISO du pays */
            country: string;
            name: string;
            /** @description Nouveau nom du vendeur, seulement s'il attend une confirmation */
            sellerName?: string;
            /** Format: uuid */
            shopId: string;
            slug: string;
            /** @enum {string} */
            state: "NOT_VERIFIED" | "PENDING" | "VERIFIED" | "NAME_TO_REVIEW" | "WITHDRAWN" | "SUSPENDED";
            /** Format: date-time */
            verifiedAt?: string;
        };
        VerificationPage: {
            items: components["schemas"]["VerificationEntry"][];
            /** Format: int32 */
            limit: number;
            /** Format: int32 */
            offset: number;
            /**
             * Format: int64
             * @description Total des boutiques qui correspondent
             */
            total: number;
        };
        VerificationResponse: {
            /** @description La vitrine affiche le badge */
            identityVerified: boolean;
            /** @enum {string} */
            state: "NOT_VERIFIED" | "PENDING" | "VERIFIED" | "NAME_TO_REVIEW" | "WITHDRAWN" | "SUSPENDED";
            /**
             * Format: date-time
             * @description Date de la vérification
             */
            verifiedAt?: string;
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
    readCommerceAudit: {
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
    searchSupportOrders: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["SupportOrderSearch"];
            };
        };
        responses: {
            /** @description Les commandes trouvées */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["SupportOrderList"];
                };
            };
            /** @description admin.invalid-search */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["SupportOrderList"];
                };
            };
            /** @description auth.forbidden */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["SupportOrderList"];
                };
            };
        };
    };
    readSupportOrder: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                shopId: string;
                orderId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description La commande */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["SupportOrderDetail"];
                };
            };
            /** @description auth.forbidden */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["SupportOrderDetail"];
                };
            };
            /** @description order.not-found */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["SupportOrderDetail"];
                };
            };
        };
    };
    readAdminOverview: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description Les chiffres */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["AdminOverview"];
                };
            };
            /** @description auth.forbidden */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["AdminOverview"];
                };
            };
        };
    };
    listProductReports: {
        parameters: {
            query?: {
                status?: "OPEN" | "DISMISSED" | "UPHELD";
                limit?: number;
                offset?: number;
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description Une page de signalements */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["AdminReportPage"];
                };
            };
            /** @description auth.forbidden */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["AdminReportPage"];
                };
            };
        };
    };
    restoreProduct: {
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
                "application/json": components["schemas"]["ReportReasonRequest"];
            };
        };
        responses: {
            /** @description Produit rétabli */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description report.decision-invalid */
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
            /** @description report.not-found */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description product.not-removed */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    decideProductReport: {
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
                "application/json": components["schemas"]["ReportDecisionRequest"];
            };
        };
        responses: {
            /** @description Le signalement traité */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["AdminReport"];
                };
            };
            /** @description report.decision-invalid */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["AdminReport"];
                };
            };
            /** @description auth.forbidden, auth.reauthentication-required */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["AdminReport"];
                };
            };
            /** @description report.not-found */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["AdminReport"];
                };
            };
            /** @description report.already-decided */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["AdminReport"];
                };
            };
        };
    };
    eraseProductReport: {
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
                "application/json": components["schemas"]["ReportReasonRequest"];
            };
        };
        responses: {
            /** @description Le signalement sans commentaire */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["AdminReport"];
                };
            };
            /** @description report.decision-invalid */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["AdminReport"];
                };
            };
            /** @description auth.forbidden, auth.reauthentication-required */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["AdminReport"];
                };
            };
            /** @description report.not-found */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["AdminReport"];
                };
            };
        };
    };
    list: {
        parameters: {
            query?: {
                q?: string;
                moderationStatus?: "ACTIVE" | "SUSPENDED" | "BANNED";
                status?: "DRAFT" | "PUBLISHED" | "SUSPENDED" | "CLOSED";
                country?: string;
                limit?: number;
                offset?: number;
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description Une page de boutiques */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ShopPage"];
                };
            };
            /** @description shop.invalid-filter */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ShopPage"];
                };
            };
            /** @description auth.forbidden */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ShopPage"];
                };
            };
        };
    };
    get_2: {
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
            /** @description La fiche et son historique */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ShopDetail"];
                };
            };
            /** @description auth.forbidden */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ShopDetail"];
                };
            };
            /** @description Boutique inconnue */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ShopDetail"];
                };
            };
        };
    };
    moderate: {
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
                "application/json": components["schemas"]["ModerationRequest"];
            };
        };
        responses: {
            /** @description La fiche à jour */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ShopDetail"];
                };
            };
            /** @description shop.moderation-reason-invalid */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ShopDetail"];
                };
            };
            /** @description auth.forbidden, auth.reauthentication-required */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ShopDetail"];
                };
            };
            /** @description Boutique inconnue */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ShopDetail"];
                };
            };
            /** @description shop.moderation-not-allowed */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ShopDetail"];
                };
            };
        };
    };
    reopen: {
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
                "application/json": components["schemas"]["ReopeningRequest"];
            };
        };
        responses: {
            /** @description Boutique rouverte */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ReopeningResponse"];
                };
            };
            /** @description shop.moderation-reason-invalid */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ReopeningResponse"];
                };
            };
            /** @description auth.forbidden, auth.reauthentication-required */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ReopeningResponse"];
                };
            };
            /** @description Boutique inconnue */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ReopeningResponse"];
                };
            };
            /** @description shop.not-reopenable */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ReopeningResponse"];
                };
            };
        };
    };
    activate: {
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
                "application/json": components["schemas"]["ManualPeriodRequest"];
            };
        };
        responses: {
            /** @description Nouvelle période */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ManualPeriodResponse"];
                };
            };
            /** @description subscription.manual-period-invalid */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ManualPeriodResponse"];
                };
            };
            /** @description auth.forbidden, auth.reauthentication-required */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ManualPeriodResponse"];
                };
            };
            /** @description subscription.not-found */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ManualPeriodResponse"];
                };
            };
            /** @description subscription.closed */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ManualPeriodResponse"];
                };
            };
        };
    };
    placeOrder: {
        parameters: {
            query?: never;
            header: {
                /** @description UUID tiré par le navigateur pour cette commande */
                "Idempotency-Key": string;
            };
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["PlaceOrderRequest"];
            };
        };
        responses: {
            /** @description Commande déjà créée avec cette clé (en-tête Idempotent-Replayed: true) */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PlacedOrderResponse"];
                };
            };
            /** @description Commande créée */
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PlacedOrderResponse"];
                };
            };
            /** @description order.invalid (champs dans fields), order.idempotency-key-missing, delivery.unknown-area ou delivery.pickup-unavailable */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PlacedOrderResponse"];
                };
            };
            /** @description Jeton présent mais invalide ou révoqué (auth.invalid-token) */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PlacedOrderResponse"];
                };
            };
            /** @description shop.not-found : boutique inconnue ou pas encore en ligne */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PlacedOrderResponse"];
                };
            };
            /** @description order.cart-changed (panier recalculé dans cart, y compris quand une autre commande a pris le stock entre-temps), order.total-changed (total actuel dans payableAmount) ou promo.rejected (reason, minOrderAmount si le minimum n'est pas atteint, et le panier sans remise dans cart), delivery.pickup-point-required ou delivery.pickup-point-unavailable */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PlacedOrderResponse"];
                };
            };
            /** @description order.payment-method-unavailable, order.idempotency-key-reused ou order.unavailable (commande impossible à enregistrer) */
            422: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PlacedOrderResponse"];
                };
            };
            /** @description order.too-many ou promo.too-many (trop de codes différents essayés) : réessayer après Retry-After */
            429: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PlacedOrderResponse"];
                };
            };
            /** @description order.stock-busy : article très demandé, réessayer après Retry-After (1 s) */
            503: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PlacedOrderResponse"];
                };
            };
        };
    };
    listBuyerOrders: {
        parameters: {
            query: {
                shop: string;
                page?: number;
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
                    "*/*": components["schemas"]["BuyerOrderPage"];
                };
            };
            /** @description mfa.required */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["BuyerOrderPage"];
                };
            };
            /** @description shop.not-found */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["BuyerOrderPage"];
                };
            };
        };
    };
    listBuyerAddresses: {
        parameters: {
            query: {
                shop: string;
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
                    "*/*": components["schemas"]["BuyerAddress"][];
                };
            };
            /** @description mfa.required */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["BuyerAddress"][];
                };
            };
            /** @description shop.not-found */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["BuyerAddress"][];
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
                    "*/*": components["schemas"]["CommerceExport"];
                };
            };
            /** @description auth.reauthentication-required ou mfa.required */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["CommerceExport"];
                };
            };
            /** @description privacy.export-limit (retryAfterSeconds) */
            429: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["CommerceExport"];
                };
            };
            /** @description privacy.unavailable */
            503: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["CommerceExport"];
                };
            };
        };
    };
    getBuyerOrder: {
        parameters: {
            query: {
                shop: string;
            };
            header?: never;
            path: {
                orderId: string;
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
                    "*/*": components["schemas"]["PlacedOrderResponse"];
                };
            };
            /** @description mfa.required */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PlacedOrderResponse"];
                };
            };
            /** @description order.not-found (aussi pour la commande d'un autre compte) */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PlacedOrderResponse"];
                };
            };
        };
    };
    publicDomain: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                host: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description La boutique du domaine */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PublicDomainResponse"];
                };
            };
            /** @description Aucune boutique ne sert ce domaine */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PublicDomainResponse"];
                };
            };
        };
    };
    plans: {
        parameters: {
            query: {
                country: string;
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description Les offres proposées */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PublicPlan"][];
                };
            };
            /** @description plans.country-invalid */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PublicPlan"][];
                };
            };
        };
    };
    page: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                token: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description La période à payer */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["RenewalPage"];
                };
            };
            /** @description Jeton faux ou période qui n'est plus due */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["RenewalPage"];
                };
            };
            /** @description subscription.too-many : réessayer après Retry-After */
            429: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["RenewalPage"];
                };
            };
        };
    };
    checkout_1: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                token: string;
            };
            cookie?: never;
        };
        requestBody?: {
            content: {
                "application/json": components["schemas"]["RenewalCheckoutRequest"];
            };
        };
        responses: {
            /** @description L'échéance et le jeton de paiement */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["CheckoutResponse"];
                };
            };
            /** @description Jeton faux ou période qui n'est plus due */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["CheckoutResponse"];
                };
            };
            /** @description subscription.payment-unavailable ou subscription.amount-changed */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["CheckoutResponse"];
                };
            };
            /** @description subscription.too-many : réessayer après Retry-After */
            429: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["CheckoutResponse"];
                };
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
                content: {
                    "*/*": components["schemas"]["PublicShopResponse"];
                };
            };
        };
    };
    publicAds: {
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
            /** @description Bannières, emplacements, bandeau et vente flash */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PublicAdsResponse"];
                };
            };
            /** @description Boutique inconnue ou pas en ligne */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PublicAdsResponse"];
                };
            };
        };
    };
    getCart: {
        parameters: {
            query?: {
                /** @description Commune de livraison : ajoute les frais de sa zone (400 delivery.unknown-area si aucune zone ne la livre) */
                area?: string;
                /** @description Retrait à la boutique, sans frais (400 delivery.pickup-unavailable si la boutique ne le propose pas) */
                pickup?: boolean;
                /** @description Code promo saisi (sans état, comme la commune) : remise sur les articles, ou promoProblem s'il est refusé */
                promo?: string;
            };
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
                content: {
                    "*/*": components["schemas"]["PricedCart"];
                };
            };
            /** @description promo.too-many : trop de codes différents essayés, réessayer après Retry-After */
            429: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PricedCart"];
                };
            };
        };
    };
    replaceCart: {
        parameters: {
            query?: {
                /** @description Commune de livraison : ajoute les frais de sa zone (400 delivery.unknown-area si aucune zone ne la livre) */
                area?: string;
                /** @description Retrait à la boutique, sans frais (400 delivery.pickup-unavailable si la boutique ne le propose pas) */
                pickup?: boolean;
            };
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
                content: {
                    "*/*": components["schemas"]["PricedCart"];
                };
            };
            /** @description Boutique inconnue ou pas encore en ligne */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PricedCart"];
                };
            };
            /** @description cart.too-many : trop de nouveaux paniers depuis cette adresse, réessayer après Retry-After */
            429: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PricedCart"];
                };
            };
        };
    };
    validateCart: {
        parameters: {
            query?: {
                /** @description Commune de livraison : ajoute les frais de sa zone (400 delivery.unknown-area si aucune zone ne la livre) */
                area?: string;
                /** @description Retrait à la boutique, sans frais (400 delivery.pickup-unavailable si la boutique ne le propose pas) */
                pickup?: boolean;
                /** @description Code promo saisi (sans état, comme la commune) : remise sur les articles, ou promoProblem s'il est refusé */
                promo?: string;
                /** @description Point de retrait choisi (avec pickup) ; obligatoire si la boutique en propose plusieurs */
                pickupPointId?: string;
            };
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
                content: {
                    "*/*": components["schemas"]["PricedCart"];
                };
            };
            /** @description Panier vide ou à corriger, delivery.pickup-point-required ou delivery.pickup-point-unavailable */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PricedCart"];
                };
            };
            /** @description promo.too-many : trop de codes différents essayés, réessayer après Retry-After */
            429: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PricedCart"];
                };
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
                content: {
                    "*/*": components["schemas"]["CategoryResponse"][];
                };
            };
        };
    };
    getShopDelivery: {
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
            /** @description Les réglages de livraison */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["DeliveryResponse"];
                };
            };
            /** @description Boutique inconnue ou pas encore en ligne */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["DeliveryResponse"];
                };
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
                promo?: boolean;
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
                content: {
                    "*/*": components["schemas"]["PublicProductPage"];
                };
            };
        };
    };
    facets: {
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
            /** @description Les filtres de la boutique */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["SearchFacets"];
                };
            };
            /** @description search.not-included : l'offre de la boutique n'inclut pas la recherche avancée */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["SearchFacets"];
                };
            };
            /** @description Boutique inconnue ou pas encore en ligne */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["SearchFacets"];
                };
            };
            /** @description search.too-many : trop de requêtes depuis cette adresse, réessayer après Retry-After */
            429: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["SearchFacets"];
                };
            };
        };
    };
    search: {
        parameters: {
            query?: {
                /** @description Mots cherchés, 100 caractères au plus */
                q?: string;
                /** @description Identifiant de catégorie */
                category?: string;
                /** @description Prix minimum, en unités entières de la devise de la boutique */
                minPrice?: number;
                /** @description Prix maximum, en unités entières de la devise de la boutique */
                maxPrice?: number;
                /** @description Seulement les produits disponibles (la variante choisie, avec `option`) */
                inStock?: boolean;
                /** @description relevance (défaut avec q), newest (défaut sans q), price_asc ou price_desc */
                sort?: string;
                /** @description Option de variante « Nom:valeur », répétable (5 noms au plus) ; un même nom répété accepte l'une de ses valeurs */
                option?: string[];
                /** @description `nextCursor` de la page précédente */
                cursor?: string;
                /** @description Produits par page, 24 par défaut, 48 au plus */
                limit?: number;
                /** @description Rendre le nom et le début de la description en morceaux, ceux qui correspondent marqués */
                highlight?: boolean;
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
                    "*/*": components["schemas"]["SearchPage"];
                };
            };
            /** @description search.invalid : paramètre refusé (champs dans `fields`) */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["SearchPage"];
                };
            };
            /** @description search.not-included : l'offre de la boutique n'inclut pas la recherche avancée */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["SearchPage"];
                };
            };
            /** @description Boutique inconnue ou pas encore en ligne */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["SearchPage"];
                };
            };
            /** @description search.too-many : trop de requêtes depuis cette adresse, réessayer après Retry-After */
            429: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["SearchPage"];
                };
            };
        };
    };
    suggest: {
        parameters: {
            query?: {
                /** @description Début de ce que le client tape, 100 caractères au plus */
                q?: string;
            };
            header?: never;
            path: {
                slug: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description Les suggestions, éventuellement aucune */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["SuggestionList"];
                };
            };
            /** @description search.invalid : requête trop longue */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["SuggestionList"];
                };
            };
            /** @description search.not-included : l'offre de la boutique n'inclut pas la recherche avancée */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["SuggestionList"];
                };
            };
            /** @description Boutique inconnue ou pas encore en ligne */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["SuggestionList"];
                };
            };
            /** @description search.too-many : trop de requêtes depuis cette adresse, réessayer après Retry-After */
            429: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["SuggestionList"];
                };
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
                content: {
                    "*/*": components["schemas"]["PublicProductDetail"];
                };
            };
        };
    };
    reportToShop: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                slug: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["ProductReportRequest"];
            };
        };
        responses: {
            /** @description Reçu */
            202: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description report.invalid : motif absent ou commentaire trop long */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    getSmsSubscription: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                slug: string;
                token: string;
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
                    "*/*": components["schemas"]["SmsSubscription"];
                };
            };
            /** @description Lien inconnu ou falsifié */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["SmsSubscription"];
                };
            };
        };
    };
    stopSmsOffers: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                slug: string;
                token: string;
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
                    "*/*": components["schemas"]["SmsSubscription"];
                };
            };
            /** @description Lien inconnu ou falsifié */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["SmsSubscription"];
                };
            };
        };
    };
    track: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                /** @description Jeton du lien de suivi (43 caractères, base64url) ou code court reçu par message (12) */
                token: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description L'avancement de la commande */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["TrackingView"];
                };
            };
            /** @description Jeton inconnu ou malformé */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["TrackingView"];
                };
            };
            /** @description tracking.too-many : trop de jetons inconnus depuis cette adresse, réessayer après Retry-After */
            429: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["TrackingView"];
                };
            };
        };
    };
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
            /** @description shop.incomplete, shop.name-invalid, shop.color-invalid, shop.country-unavailable, slug.invalid ou slug.reserved */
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
    listShopAds: {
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
                    "*/*": components["schemas"]["AdsResponse"];
                };
            };
        };
    };
    createShopAd: {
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
                "application/json": components["schemas"]["AdRequest"];
            };
        };
        responses: {
            /** @description Publicité ajoutée */
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["AdResponse"];
                };
            };
            /** @description ad.invalid (champs dans fields) */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["AdResponse"];
                };
            };
            /** @description ad.limit-reached ou shop.closed */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["AdResponse"];
                };
            };
        };
    };
    reorderShopAds: {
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
                "application/json": components["schemas"]["AdOrderRequest"];
            };
        };
        responses: {
            /** @description ad.conflict : la liste a changé entre-temps */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["AdsResponse"];
                };
            };
        };
    };
    changeShopAdSettings: {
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
                "application/json": components["schemas"]["AdSettingsRequest"];
            };
        };
        responses: {
            /** @description ad.invalid (champs dans fields) */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["AdsResponse"];
                };
            };
        };
    };
    updateShopAd: {
        parameters: {
            query?: never;
            header?: {
                "If-Match"?: string;
            };
            path: {
                shopId: string;
                adId: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["AdRequest"];
            };
        };
        responses: {
            /** @description ad.invalid (champs dans fields, dont If-Match absent) */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["AdResponse"];
                };
            };
            /** @description ad.not-found */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["AdResponse"];
                };
            };
            /** @description ad.conflict ou shop.closed */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["AdResponse"];
                };
            };
        };
    };
    deleteShopAd: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                shopId: string;
                adId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description Publicité supprimée */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description ad.not-found */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    listBlockedPhones: {
        parameters: {
            query?: {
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
                    "*/*": components["schemas"]["BlockedPhonePage"];
                };
            };
        };
    };
    blockPhone: {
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
                "application/json": components["schemas"]["BlockedPhoneRequest"];
            };
        };
        responses: {
            /** @description Numéro déjà bloqué */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["BlockedPhoneResponse"];
                };
            };
            /** @description Numéro bloqué */
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["BlockedPhoneResponse"];
                };
            };
            /** @description blocked-phone.invalid */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["BlockedPhoneResponse"];
                };
            };
        };
    };
    unblockPhone: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                shopId: string;
                blockedPhoneId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description Numéro débloqué */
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
                content: {
                    "*/*": components["schemas"]["CategoryResponse"];
                };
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
    closure: {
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
            /** @description La fermeture en cours */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ClosureResponse"];
                };
            };
            /** @description Boutique ouverte */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ClosureResponse"];
                };
            };
        };
    };
    close: {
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
                "application/json": components["schemas"]["ClosureRequest"];
            };
        };
        responses: {
            /** @description Boutique fermée, effacement à venir */
            202: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ClosureResponse"];
                };
            };
            /** @description shop.name-mismatch */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ClosureResponse"];
                };
            };
            /** @description auth.forbidden, auth.reauthentication-required */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ClosureResponse"];
                };
            };
            /** @description shop.orders-in-progress */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ClosureResponse"];
                };
            };
        };
    };
    listCustomers: {
        parameters: {
            query?: {
                /** @description Texte cherché dans le nom, le téléphone ou l'e-mail */
                q?: string;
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
                    "*/*": components["schemas"]["CustomerPage"];
                };
            };
        };
    };
    getCustomer: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                shopId: string;
                customerId: string;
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
                    "*/*": components["schemas"]["CustomerDetail"];
                };
            };
            /** @description customer.not-found */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["CustomerDetail"];
                };
            };
        };
    };
    updateCustomer: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                shopId: string;
                customerId: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["CustomerRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["CustomerResponse"];
                };
            };
            /** @description customer.invalid (champs dans fields) */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["CustomerResponse"];
                };
            };
            /** @description customer.not-found */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["CustomerResponse"];
                };
            };
            /** @description customer.email-taken, customer.erased ou customer.conflict */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["CustomerResponse"];
                };
            };
        };
    };
    eraseCustomer: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                shopId: string;
                customerId: string;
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
                    "*/*": components["schemas"]["CustomerErasureResponse"];
                };
            };
            /** @description auth.forbidden : réservé au propriétaire de la boutique ; auth.reauthentication-required */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["CustomerErasureResponse"];
                };
            };
            /** @description customer.not-found */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["CustomerErasureResponse"];
                };
            };
            /** @description customer.orders-in-progress ou customer.conflict */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["CustomerErasureResponse"];
                };
            };
        };
    };
    exportCustomer: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                shopId: string;
                customerId: string;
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
                    "*/*": components["schemas"]["CustomerExport"];
                };
            };
            /** @description auth.forbidden : réservé au propriétaire de la boutique ; auth.reauthentication-required */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["CustomerExport"];
                };
            };
            /** @description customer.not-found */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["CustomerExport"];
                };
            };
        };
    };
    revokeMarketingConsent: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                shopId: string;
                customerId: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["ConsentRevocationRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["CustomerResponse"];
                };
            };
            /** @description customer.invalid (champs dans fields) */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["CustomerResponse"];
                };
            };
            /** @description customer.not-found */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["CustomerResponse"];
                };
            };
        };
    };
    getDashboard: {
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
                    "*/*": components["schemas"]["DashboardResponse"];
                };
            };
        };
    };
    getDelivery: {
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
                    "*/*": components["schemas"]["DeliveryResponse"];
                };
            };
        };
    };
    saveDeliveryOptions: {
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
                "application/json": components["schemas"]["DeliveryOptionsRequest"];
            };
        };
        responses: {
            /** @description delivery.invalid (champs dans fields) */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["DeliveryResponse"];
                };
            };
            /** @description delivery.conflict : modifiées entre-temps */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["DeliveryResponse"];
                };
            };
        };
    };
    listPickupPoints: {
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
            /** @description Les points de retrait */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PickupPointResponse"][];
                };
            };
            /** @description plan.feature-unavailable : l'offre n'inclut pas les points */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PickupPointResponse"][];
                };
            };
        };
    };
    createPickupPoint: {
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
                "application/json": components["schemas"]["PickupPointRequest"];
            };
        };
        responses: {
            /** @description Point créé */
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PickupPointResponse"];
                };
            };
            /** @description delivery.invalid (champs dans fields) */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PickupPointResponse"];
                };
            };
            /** @description plan.feature-unavailable */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PickupPointResponse"];
                };
            };
            /** @description delivery.too-many-pickup-points */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PickupPointResponse"];
                };
            };
        };
    };
    updatePickupPoint: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                shopId: string;
                pointId: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["PickupPointRequest"];
            };
        };
        responses: {
            /** @description Point modifié */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PickupPointResponse"];
                };
            };
            /** @description delivery.invalid (champs dans fields) */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PickupPointResponse"];
                };
            };
            /** @description plan.feature-unavailable */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PickupPointResponse"];
                };
            };
            /** @description delivery.pickup-point-not-found */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PickupPointResponse"];
                };
            };
            /** @description delivery.conflict : modifié entre-temps */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PickupPointResponse"];
                };
            };
        };
    };
    deletePickupPoint: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                shopId: string;
                pointId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description Point supprimé */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description plan.feature-unavailable */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description delivery.pickup-point-not-found */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    createZone: {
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
                "application/json": components["schemas"]["ZoneRequest"];
            };
        };
        responses: {
            /** @description Zone créée */
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["Zone"];
                };
            };
            /** @description delivery.invalid (champs dans fields) */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["Zone"];
                };
            };
            /** @description delivery.area-taken (communes dans areas) ou delivery.too-many-zones */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["Zone"];
                };
            };
        };
    };
    updateZone: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                shopId: string;
                zoneId: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["ZoneRequest"];
            };
        };
        responses: {
            /** @description delivery.invalid (champs dans fields) */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["Zone"];
                };
            };
            /** @description delivery.zone-not-found */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["Zone"];
                };
            };
            /** @description delivery.area-taken (communes dans areas) */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["Zone"];
                };
            };
        };
    };
    deleteZone: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                shopId: string;
                zoneId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description Zone supprimée */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description delivery.zone-not-found */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    listDomains: {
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
            /** @description Les domaines de la boutique */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["DomainsResponse"];
                };
            };
        };
    };
    addDomain: {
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
                "application/json": components["schemas"]["AddDomainRequest"];
            };
        };
        responses: {
            /** @description Domaine saisi, à pointer */
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["DomainsResponse"];
                };
            };
            /** @description domain.invalid */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["DomainsResponse"];
                };
            };
            /** @description plan.feature-unavailable, auth.reauthentication-required */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["DomainsResponse"];
                };
            };
            /** @description domain.already-added, domain.limit-reached ou shop.closed */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["DomainsResponse"];
                };
            };
        };
    };
    removeDomain: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                shopId: string;
                domainId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description Les domaines restants */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["DomainsResponse"];
                };
            };
            /** @description auth.reauthentication-required */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["DomainsResponse"];
                };
            };
            /** @description domain.unknown */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["DomainsResponse"];
                };
            };
        };
    };
    checkDomain: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                shopId: string;
                domainId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description Les domaines, avec le résultat */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["DomainsResponse"];
                };
            };
            /** @description plan.feature-unavailable, auth.reauthentication-required */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["DomainsResponse"];
                };
            };
            /** @description domain.unknown */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["DomainsResponse"];
                };
            };
            /** @description domain.check-too-often */
            429: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["DomainsResponse"];
                };
            };
        };
    };
    setPrimaryDomain: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                shopId: string;
                domainId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description Les domaines */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["DomainsResponse"];
                };
            };
            /** @description plan.feature-unavailable, auth.reauthentication-required */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["DomainsResponse"];
                };
            };
            /** @description domain.unknown */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["DomainsResponse"];
                };
            };
            /** @description domain.not-active ou shop.closed */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["DomainsResponse"];
                };
            };
        };
    };
    exportInvoices: {
        parameters: {
            query: {
                /** @description Premier jour */
                from: string;
                /** @description Dernier jour */
                to: string;
                /** @description Langue des colonnes : fr ou en */
                lang?: string;
            };
            header?: never;
            path: {
                shopId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description Le fichier CSV */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "text/csv": string;
                };
            };
            /** @description export.invalid-period */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description auth.forbidden : réservé au propriétaire ; auth.reauthentication-required ; plan.feature-unavailable */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description export.too-large */
            422: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    exportSales: {
        parameters: {
            query: {
                /** @description Premier jour */
                from: string;
                /** @description Dernier jour */
                to: string;
                /** @description Langue des colonnes : fr ou en */
                lang?: string;
            };
            header?: never;
            path: {
                shopId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description Le fichier CSV */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "text/csv": string;
                };
            };
            /** @description export.invalid-period */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description auth.forbidden : réservé au propriétaire ; auth.reauthentication-required ; plan.feature-unavailable */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description export.too-large */
            422: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    listInvoices: {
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
            /** @description La liste */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["InvoiceSummary"][];
                };
            };
            /** @description auth.forbidden : réservé au propriétaire */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["InvoiceSummary"][];
                };
            };
        };
    };
    downloadInvoice: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                shopId: string;
                invoiceId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description Le PDF de la facture */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/pdf": string;
                };
            };
            /** @description auth.forbidden : réservé au propriétaire */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description invoice.not-found */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description invoice.pdf-pending : le PDF n'est pas encore prêt */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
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
                content: {
                    "*/*": components["schemas"]["UploadResponse"];
                };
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
            /** @description media.not-found */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["MediaResponse"];
                };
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
                content: {
                    "*/*": components["schemas"]["MediaResponse"];
                };
            };
        };
    };
    listOrders: {
        parameters: {
            query?: {
                status?: "PENDING_PAYMENT" | "PAID" | "PREPARING" | "SHIPPED" | "DELIVERED" | "CANCELLED" | "REFUNDED";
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
                    "*/*": components["schemas"]["OrderPage"];
                };
            };
            /** @description order.invalid : statut inconnu */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["OrderPage"];
                };
            };
        };
    };
    getOrder: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                shopId: string;
                orderId: string;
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
                    "*/*": components["schemas"]["OrderDetail"];
                };
            };
            /** @description order.not-found */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["OrderDetail"];
                };
            };
        };
    };
    refund: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                shopId: string;
                orderId: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["RefundRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["OrderDetail"];
                };
            };
            /** @description order.invalid (champs dans fields) */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["OrderDetail"];
                };
            };
            /** @description auth.forbidden : réservé au propriétaire de la boutique */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["OrderDetail"];
                };
            };
            /** @description order.not-found */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["OrderDetail"];
                };
            };
            /** @description order.transition-forbidden ou order.conflict */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["OrderDetail"];
                };
            };
        };
    };
    changeStatus: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                shopId: string;
                orderId: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["OrderStatusRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["OrderDetail"];
                };
            };
            /** @description order.invalid (champs dans fields) */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["OrderDetail"];
                };
            };
            /** @description order.not-found */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["OrderDetail"];
                };
            };
            /** @description order.transition-forbidden (from, to) ou order.conflict : modifiée entre-temps, relire puis réessayer */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["OrderDetail"];
                };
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
                content: {
                    "*/*": components["schemas"]["ProductResponse"];
                };
            };
            /** @description catalog.quota-reached : plafond de produits de l'offre atteint */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ProductResponse"];
                };
            };
        };
    };
    importProducts: {
        parameters: {
            query?: {
                dryRun?: boolean;
            };
            header?: never;
            path: {
                shopId: string;
            };
            cookie?: never;
        };
        requestBody?: {
            content: {
                "multipart/form-data": {
                    /** Format: binary */
                    file: string;
                };
            };
        };
        responses: {
            /** @description Rapport par ligne : créé, mis à jour, inchangé, erreur ou ignoré */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ImportReport"];
                };
            };
            /** @description import.missing-columns, import.invalid-encoding, import.too-many-rows, import.too-many-columns, import.cell-too-long, import.malformed, import.empty */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ImportReport"];
                };
            };
            /** @description plan.feature-unavailable : l'offre n'inclut pas l'import */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ImportReport"];
                };
            };
            /** @description catalog.quota-reached ; remaining : produits encore acceptés */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ImportReport"];
                };
            };
            /** @description import.too-large : plus de 2 Mo */
            413: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ImportReport"];
                };
            };
        };
    };
    template: {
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
                    "text/csv;charset=UTF-8": string;
                };
            };
            /** @description plan.feature-unavailable */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "text/csv;charset=UTF-8": string;
                };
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
            /** @description catalog.not-found */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ProductResponse"];
                };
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
            /** @description product.conflict, product.removed ou catalog.quota-reached */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ProductResponse"];
                };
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
    listPromoCodes: {
        parameters: {
            query?: {
                /** @description active, scheduled, expired ou inactive */
                status?: string;
            };
            header?: never;
            path: {
                shopId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description promo.invalid : statut inconnu */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PromoCodeResponse"][];
                };
            };
        };
    };
    createPromoCode: {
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
                "application/json": components["schemas"]["PromoCodeRequest"];
            };
        };
        responses: {
            /** @description Code créé */
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PromoCodeResponse"];
                };
            };
            /** @description promo.invalid (champs dans fields) */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PromoCodeResponse"];
                };
            };
            /** @description promo.code-taken */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PromoCodeResponse"];
                };
            };
        };
    };
    updatePromoCode: {
        parameters: {
            query?: never;
            header?: {
                "If-Match"?: string;
            };
            path: {
                shopId: string;
                promoCodeId: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["PromoCodeRequest"];
            };
        };
        responses: {
            /** @description promo.invalid (champs dans fields, dont If-Match absent) */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PromoCodeResponse"];
                };
            };
            /** @description promo.not-found */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PromoCodeResponse"];
                };
            };
            /** @description promo.conflict, promo.code-taken ou promo.in-use */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PromoCodeResponse"];
                };
            };
        };
    };
    deletePromoCode: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                shopId: string;
                promoCodeId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description Code supprimé */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description promo.not-found */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description promo.in-use : le code a déjà servi */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    activatePromoCode: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                shopId: string;
                promoCodeId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description promo.not-found */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PromoCodeResponse"];
                };
            };
        };
    };
    deactivatePromoCode: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                shopId: string;
                promoCodeId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description promo.not-found */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PromoCodeResponse"];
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
            /** @description shop.legal-incomplete (informations légales à compléter), shop.not-publishable (boutique suspendue ou fermée) ou shop.subscription-required (abonnement pas actif) */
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
    countSmsSubscribers: {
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
                    "*/*": components["schemas"]["SmsSubscribers"];
                };
            };
        };
    };
    getStats: {
        parameters: {
            query?: {
                /** @description 7, 30 ou 90 derniers jours, jour courant compris */
                days?: number;
                /** @description Premier jour d'une période personnalisée (avec to) */
                from?: string;
                /** @description Dernier jour d'une période personnalisée (avec from) */
                to?: string;
                /** @description Un point de la courbe par DAY, WEEK ou MONTH ; selon la durée par défaut */
                granularity?: "DAY" | "WEEK" | "MONTH";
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
                    "*/*": components["schemas"]["StatsResponse"];
                };
            };
            /** @description stats.invalid-period */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["StatsResponse"];
                };
            };
        };
    };
    get_1: {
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
            /** @description L'abonnement */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["SubscriptionResponse"];
                };
            };
            /** @description auth.forbidden : le jeton ne donne pas accès à cette boutique */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["SubscriptionResponse"];
                };
            };
            /** @description subscription.not-found */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["SubscriptionResponse"];
                };
            };
        };
    };
    latest: {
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
            /** @description L'échéance */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["CheckoutResponse"];
                };
            };
            /** @description subscription.no-checkout ou subscription.not-found */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["CheckoutResponse"];
                };
            };
        };
    };
    checkout: {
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
                "application/json": components["schemas"]["CheckoutRequest"];
            };
        };
        responses: {
            /** @description L'échéance et le jeton de paiement */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["CheckoutResponse"];
                };
            };
            /** @description subscription.checkout-invalid */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["CheckoutResponse"];
                };
            };
            /** @description subscription.not-found */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["CheckoutResponse"];
                };
            };
            /** @description subscription.amount-changed, subscription.payment-unavailable, subscription.not-due ou subscription.closed */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["CheckoutResponse"];
                };
            };
        };
    };
    inviteMember: {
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
                "application/json": components["schemas"]["TeamInvitationRequest"];
            };
        };
        responses: {
            /** @description Invitation créée */
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["TeamInvitationSent"];
                };
            };
            /** @description team.contact-invalid ou team.name-invalid */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["TeamInvitationSent"];
                };
            };
            /** @description auth.forbidden, auth.reauthentication-required ou team.not-in-plan */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["TeamInvitationSent"];
                };
            };
            /** @description team.limit-reached, team.already-invited ou team.already-member */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["TeamInvitationSent"];
                };
            };
            /** @description team.too-many */
            429: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["TeamInvitationSent"];
                };
            };
            /** @description team.unavailable */
            503: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["TeamInvitationSent"];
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
    listAdminPlans: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description Les offres */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["AdminPlanList"];
                };
            };
            /** @description auth.forbidden */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["AdminPlanList"];
                };
            };
        };
    };
    setAdminPlanAvailability: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                code: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["AdminAvailabilityRequest"];
            };
        };
        responses: {
            /** @description L'offre à jour */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["AdminPlan"];
                };
            };
            /** @description plans.change-invalid */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["AdminPlan"];
                };
            };
            /** @description auth.forbidden, auth.reauthentication-required */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["AdminPlan"];
                };
            };
            /** @description plans.not-found */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["AdminPlan"];
                };
            };
            /** @description plans.no-price, plans.default-plan */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["AdminPlan"];
                };
            };
        };
    };
    addAdminPlanPrice: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                code: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["AdminPriceRequest"];
            };
        };
        responses: {
            /** @description L'offre à jour */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["AdminPlan"];
                };
            };
            /** @description plans.change-invalid, plans.notice-too-short */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["AdminPlan"];
                };
            };
            /** @description auth.forbidden, auth.reauthentication-required */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["AdminPlan"];
                };
            };
            /** @description plans.not-found */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["AdminPlan"];
                };
            };
            /** @description plans.price-exists */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["AdminPlan"];
                };
            };
        };
    };
    listVerifications: {
        parameters: {
            query?: {
                status?: "NOT_VERIFIED" | "PENDING" | "VERIFIED" | "NAME_TO_REVIEW" | "WITHDRAWN" | "SUSPENDED";
                limit?: number;
                offset?: number;
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description Une page */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["VerificationPage"];
                };
            };
            /** @description auth.forbidden */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["VerificationPage"];
                };
            };
        };
    };
    decideVerification: {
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
                "application/json": components["schemas"]["DecisionRequest"];
            };
        };
        responses: {
            /** @description La vérification à jour */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["VerificationResponse"];
                };
            };
            /** @description shop.moderation-reason-invalid, shop.invalid-filter */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["VerificationResponse"];
                };
            };
            /** @description auth.forbidden, auth.reauthentication-required */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["VerificationResponse"];
                };
            };
            /** @description Boutique inconnue */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["VerificationResponse"];
                };
            };
            /** @description shop.verification-not-allowed */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["VerificationResponse"];
                };
            };
        };
    };
    verification: {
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
            /** @description L'état et le badge */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["VerificationResponse"];
                };
            };
        };
    };
}
