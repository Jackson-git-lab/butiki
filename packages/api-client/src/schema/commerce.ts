// Généré depuis contracts/openapi/commerce.json par `pnpm api:generate`. Ne pas modifier à la main.

export interface paths {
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
         * @description Prix, frais de livraison et frais de paiement sont recalculés par le serveur. Le client envoie le montant qu'il a vu : s'il diffère, la commande est refusée. Avec la même clé d'idempotence et le même contenu, un nouvel envoi renvoie la commande déjà créée, sans le jeton de suivi (donné une seule fois, à la création : la base n'en garde que l'empreinte).
         */
        post: operations["placeOrder"];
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
    "/shops/{shopId}/subscription": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        /**
         * Abonnement de la boutique
         * @description Statut, offre, dates, échéance ouverte, possibilité de payer en ligne, produits utilisés et plafonds. Lisible par le propriétaire et les employés.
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
         * @description Redirige (302) vers une URL signée du compartiment privé, valable 5 minutes, qui force le téléchargement. Réservé au propriétaire.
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
}
export type webhooks = Record<string, never>;
export interface components {
    schemas: {
        AppearanceRequest: {
            /** @enum {string} */
            template?: "FASHION" | "GROCERY" | "GENERAL";
            theme?: components["schemas"]["ShopTheme"];
        };
        Contact: {
            phone?: string;
            address?: string;
            hours?: string;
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
        ShopResponse: {
            /** Format: uuid */
            id?: string;
            slug?: string;
            name?: string;
            /** @enum {string} */
            category?: "FASHION_BEAUTY" | "FOOD" | "CRAFTS" | "ELECTRONICS" | "HOME" | "OTHER";
            /** @enum {string} */
            template?: "FASHION" | "GROCERY" | "GENERAL";
            /** @description Code ISO du pays ; la devise et la langue de la vitrine en découlent. */
            country?: string;
            currency?: string;
            locale?: string;
            theme?: components["schemas"]["ShopTheme"];
            /** @enum {string} */
            status?: "DRAFT" | "PUBLISHED" | "SUSPENDED" | "CLOSED";
            legalComplete?: boolean;
            /** Format: date-time */
            publishedAt?: string;
            /** Format: date-time */
            createdAt?: string;
        };
        ProductImage: {
            /** Format: uuid */
            mediaId?: string;
            url?: string;
            srcset?: string;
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
        VariantRequest: {
            /** Format: uuid */
            id?: string;
            /**
             * @example {
             *       "Taille": "M",
             *       "Couleur": "Rouge"
             *     }
             */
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
            sku?: string;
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
        ZoneRequest: {
            /** @example Abidjan sud */
            name: string;
            /**
             * @example [
             *       "Koumassi",
             *       "Port-Bouët"
             *     ]
             */
            areas: string[];
            /**
             * Format: int64
             * @example 1500
             */
            feeAmount: number;
            /** @example 24 h */
            delay: string;
        };
        Zone: {
            /** Format: uuid */
            id: string;
            name: string;
            areas: string[];
            /** Format: int64 */
            feeAmount: number;
            delay: string;
        };
        DeliveryOptionsRequest: {
            pickup: boolean;
            cashOnDelivery: boolean;
            /**
             * Format: int64
             * @example 30000
             */
            freeShippingFromAmount?: number;
        };
        DeliveryResponse: {
            pickup: boolean;
            cashOnDelivery: boolean;
            /** Format: int64 */
            freeShippingFromAmount?: number;
            zones: components["schemas"]["Zone"][];
            /** @description Moyens de paiement que la boutique accepte à la commande */
            paymentMethods: ("WAVE" | "CARD" | "CASH_ON_DELIVERY")[];
            /** @description Frais des moyens de paiement en ligne ; le paiement à la livraison n'en a pas */
            onlinePayments: components["schemas"]["OnlineMethod"][];
        };
        /** @description Les frais d'un panier sont donnés par sa validation : ces taux ne servent qu'à les annoncer. */
        OnlineMethod: {
            /** @enum {string} */
            method: "WAVE" | "CARD" | "CASH_ON_DELIVERY";
            /**
             * Format: int32
             * @description Taux d'encaissement, en points de base (1 % = 100)
             */
            collectionRateBps: number;
            /**
             * Format: int32
             * @description Taux du reversement, en points de base
             */
            payoutRateBps: number;
            /**
             * Format: int64
             * @description Plus petit montant payable, frais compris
             */
            minAmount: number;
            /**
             * Format: int64
             * @description Plus grand montant payable, frais compris
             */
            maxAmount: number;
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
        DeliveryQuote: {
            /** @enum {string} */
            method: "HOME" | "PICKUP";
            area?: string;
            zoneName?: string;
            /** Format: int64 */
            feeAmount: number;
            free: boolean;
            delay?: string;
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
            delivery?: components["schemas"]["DeliveryQuote"];
            /** Format: int64 */
            payableAmount?: number;
            paymentOptions?: components["schemas"]["PaymentQuote"][];
            discount?: components["schemas"]["PromoDiscount"];
            /** Format: int64 */
            discountAmount?: number;
            promoProblem?: components["schemas"]["PromoProblem"];
        };
        PromoDiscount: {
            code: string;
            /** @enum {string} */
            kind: "PERCENT" | "FIXED";
            /** Format: int32 */
            percentOff?: number;
            /** Format: int64 */
            amountOff?: number;
        };
        PromoProblem: {
            /** @enum {string} */
            reason?: "invalid" | "not-started" | "expired" | "min-not-reached" | "exhausted" | "customer-limit";
            /** Format: int64 */
            minOrderAmount?: number;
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
        CreateShopRequest: {
            /** @example Chez Awa */
            name: string;
            /** @example chez-awa */
            slug: string;
            /** @enum {string} */
            category: "FASHION_BEAUTY" | "FOOD" | "CRAFTS" | "ELECTRONICS" | "HOME" | "OTHER";
            /** @enum {string} */
            template: "FASHION" | "GROCERY" | "GENERAL";
            /**
             * @description Code ISO 3166-1 alpha-2 ; définitif après la création
             * @example CI
             */
            country: string;
            /** @example #0f766e */
            primaryColor?: string;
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
        Size: {
            /** Format: int32 */
            width?: number;
            /** Format: uri */
            url?: string;
        };
        Create: {
            name?: string;
        };
        CategoryResponse: {
            /** Format: uuid */
            id?: string;
            name?: string;
            /** Format: int32 */
            position?: number;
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
        /** @enum {string} */
        Reason: "INVALID" | "RESERVED" | "TAKEN";
        SlugAvailability: {
            slug?: string;
            available?: boolean;
            reason?: components["schemas"]["Reason"];
        };
        PublicShopResponse: {
            /** Format: uuid */
            id?: string;
            slug?: string;
            name?: string;
            /** @enum {string} */
            template?: "FASHION" | "GROCERY" | "GENERAL";
            country?: string;
            currency?: string;
            locale?: string;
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
        SearchPage: {
            items?: components["schemas"]["SearchHit"][];
            nextCursor?: string | null;
            /** Format: int64 */
            totalItems?: number | null;
            sort?: string;
        };
        SearchHit: {
            product?: components["schemas"]["PublicProduct"];
            nameParts?: components["schemas"]["TextPart"][] | null;
            descriptionParts?: components["schemas"]["TextPart"][] | null;
        };
        TextPart: {
            text?: string;
            match?: boolean;
        };
        SuggestionList: {
            suggestions?: components["schemas"]["Suggestion"][];
        };
        Suggestion: {
            /** Format: uuid */
            productId?: string;
            name?: string;
        };
        SearchFacets: {
            /** Format: int64 */
            minPrice?: number | null;
            /** Format: int64 */
            maxPrice?: number | null;
            options?: {
                [key: string]: string[];
            };
        };
        PublicProductDetail: {
            product?: components["schemas"]["PublicProduct"];
            attributes?: {
                [key: string]: string;
            };
            variants?: components["schemas"]["PublicVariant"][];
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
        OrderItemRequest: {
            /** Format: uuid */
            productId: string;
            /**
             * Format: uuid
             * @description Déclinaison choisie ; null pour un produit simple
             */
            variantId?: string;
            /** Format: int32 */
            quantity: number;
            /**
             * Format: int64
             * @description Prix unitaire que le client a vu
             */
            seenPriceAmount: number;
        };
        OrderBuyerRequest: {
            name: string;
            phone: string;
        };
        OrderDeliveryRequest: {
            /** @enum {string} */
            method: "HOME" | "PICKUP";
            /** @description Commune, la même clé que area du panier ; obligatoire à domicile */
            area?: string;
            /** @description Quartier, obligatoire à domicile */
            district?: string;
            /** @description Repère pour le livreur */
            landmark?: string;
        };
        /** @description Ce que le client paierait avec un moyen de paiement. */
        PaymentQuote: {
            /** @enum {string} */
            method: "WAVE" | "CARD" | "CASH_ON_DELIVERY";
            /** Format: int64 */
            feeAmount: number;
            /** Format: int64 */
            payableAmount: number;
        };
        /** @description Commande telle que la vitrine l'envoie. Aucun prix n'est lu ici : les montants du corps ne servent qu'à vérifier que le client a vu les mêmes que ceux que le serveur recalcule. */
        PlaceOrderRequest: {
            shopSlug: string;
            /**
             * Format: uuid
             * @description Panier à vider une fois la commande passée
             */
            cartId: string;
            lines: components["schemas"]["OrderItemRequest"][];
            customer: components["schemas"]["OrderBuyerRequest"];
            delivery: components["schemas"]["OrderDeliveryRequest"];
            /** @enum {string} */
            paymentMethod: "WAVE" | "CARD" | "CASH_ON_DELIVERY";
            /**
             * Format: int64
             * @description Montant à payer que le client a vu (articles, livraison et frais de paiement)
             */
            expectedPayableAmount: number;
            smsMarketingConsent?: boolean;
            promoCode?: string;
        };
        PlacedOrderBuyer: {
            name: string;
            phone: string;
        };
        PlacedOrderDelivery: {
            /** @enum {string} */
            method: "HOME" | "PICKUP";
            area?: string;
            district?: string;
            landmark?: string;
            zoneName?: string;
            delay?: string;
            /** Format: int64 */
            feeAmount: number;
            free: boolean;
        };
        PlacedOrderLine: {
            /** Format: uuid */
            productId: string;
            /** Format: uuid */
            variantId?: string;
            name: string;
            variantLabel?: string;
            /** Format: int32 */
            quantity: number;
            /** Format: int64 */
            unitPriceAmount: number;
            /** Format: int64 */
            totalAmount: number;
        };
        /** @description La commande créée, telle que la vitrine l'affiche sur l'accusé de réception. */
        PlacedOrderResponse: {
            /** Format: uuid */
            id: string;
            number: string;
            /** @enum {string} */
            status: "PENDING_PAYMENT" | "PAID" | "PREPARING" | "SHIPPED" | "DELIVERED" | "CANCELLED" | "REFUNDED";
            /** @enum {string} */
            paymentMethod: "WAVE" | "CARD" | "CASH_ON_DELIVERY";
            /** Format: date-time */
            createdAt: string;
            customer: components["schemas"]["PlacedOrderBuyer"];
            delivery: components["schemas"]["PlacedOrderDelivery"];
            lines: components["schemas"]["PlacedOrderLine"][];
            /** Format: int64 */
            subtotalAmount: number;
            /** Format: int64 */
            deliveryAmount: number;
            /**
             * Format: int64
             * @description Articles et livraison, ce que reçoit le commerçant
             */
            totalAmount: number;
            /** Format: int64 */
            paymentFeeAmount: number;
            /**
             * Format: int64
             * @description Ce que paie le client : total et frais de paiement
             */
            payableAmount: number;
            currency: string;
            /**
             * @description Ce que le client doit faire ensuite : rien pour le paiement à la livraison
             * @enum {string}
             */
            nextAction: "NONE" | "PAY";
            /** @description Jeton du lien de suivi (/suivi/{jeton} sur le domaine de la boutique). Donné une seule fois, à la création : la base n'en garde que l'empreinte, un renvoi de la même clé d'idempotence ne le redonne pas (absent) */
            trackingToken?: string;
            /** @description Jeton de la page de paiement, seulement pour un paiement en ligne */
            paymentToken?: string;
            /** Format: int64 */
            discountAmount: number;
            promoCode?: string;
        };
        /** @description Une commande dans la liste du commerçant. */
        OrderSummary: {
            /** Format: uuid */
            id: string;
            number: string;
            /** @enum {string} */
            status: "PENDING_PAYMENT" | "PAID" | "PREPARING" | "SHIPPED" | "DELIVERED" | "CANCELLED" | "REFUNDED";
            /** @enum {string} */
            paymentMethod: "WAVE" | "CARD" | "CASH_ON_DELIVERY";
            /** Format: date-time */
            createdAt: string;
            customerName?: string;
            customerPhone: string;
            /** Format: int32 */
            itemCount: number;
            /** Format: int64 */
            discountAmount: number;
            promoCode?: string;
            /** Format: int64 */
            totalAmount: number;
            currency: string;
        };
        /** @description Une page de commandes : le contrat de l'API ne dépend pas de la classe Page de Spring. */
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
        /** @description Une ligne de l'historique ; from est absent pour la création. */
        Change: {
            /** @enum {string} */
            from?: "PENDING_PAYMENT" | "PAID" | "PREPARING" | "SHIPPED" | "DELIVERED" | "CANCELLED" | "REFUNDED";
            /** @enum {string} */
            to: "PENDING_PAYMENT" | "PAID" | "PREPARING" | "SHIPPED" | "DELIVERED" | "CANCELLED" | "REFUNDED";
            reason?: string;
            /** @enum {string} */
            actor: "CUSTOMER" | "MERCHANT" | "SYSTEM";
            /** Format: date-time */
            changedAt: string;
        };
        /** @description Une commande vue par le commerçant : contenu, client, livraison et historique des statuts. */
        OrderDetail: {
            /** Format: uuid */
            id: string;
            number: string;
            /** @enum {string} */
            status: "PENDING_PAYMENT" | "PAID" | "PREPARING" | "SHIPPED" | "DELIVERED" | "CANCELLED" | "REFUNDED";
            /** @enum {string} */
            paymentMethod: "WAVE" | "CARD" | "CASH_ON_DELIVERY";
            /** Format: date-time */
            createdAt: string;
            customer: components["schemas"]["PlacedOrderBuyer"];
            delivery: components["schemas"]["PlacedOrderDelivery"];
            lines: components["schemas"]["PlacedOrderLine"][];
            /** Format: int64 */
            subtotalAmount: number;
            /** Format: int64 */
            deliveryAmount: number;
            /** Format: int64 */
            discountAmount: number;
            promoCode?: string;
            /** Format: int64 */
            totalAmount: number;
            currency: string;
            history: components["schemas"]["Change"][];
            /** @description Statuts que le commerçant peut donner maintenant à la commande */
            nextStatuses: ("PENDING_PAYMENT" | "PAID" | "PREPARING" | "SHIPPED" | "DELIVERED" | "CANCELLED" | "REFUNDED")[];
        };
        /** @description Le statut que le commerçant donne à la commande : PREPARING, SHIPPED, DELIVERED ou CANCELLED. */
        OrderStatusRequest: {
            /** @enum {string} */
            status: "PENDING_PAYMENT" | "PAID" | "PREPARING" | "SHIPPED" | "DELIVERED" | "CANCELLED" | "REFUNDED";
        };
        /** @description Ce que le lien de suivi montre : l'avancement de la commande, sans aucune donnée personnelle. Ni nom, ni téléphone, ni adresse, ni repère du client ; ni identifiants internes, ni moyen de paiement, ni motif d'annulation. */
        TrackingView: {
            number: string;
            /** @enum {string} */
            status: "PENDING_PAYMENT" | "PAID" | "PREPARING" | "SHIPPED" | "DELIVERED" | "CANCELLED" | "REFUNDED";
            history: components["schemas"]["TrackingStep"][];
            shopName?: string;
            /** @description Adresse de la boutique : la vitrine vérifie que le lien est ouvert sur le domaine de la boutique */
            shopSlug?: string;
            /**
             * Format: int32
             * @description Nombre d'articles (somme des quantités)
             */
            itemCount: number;
            items: components["schemas"]["TrackingItem"][];
            /** Format: int64 */
            totalAmount: number;
            currency: string;
            /** @enum {string} */
            deliveryMethod: "HOME" | "PICKUP";
        };
        /** @description Un changement de statut et sa date. */
        TrackingStep: {
            /** @enum {string} */
            status: "PENDING_PAYMENT" | "PAID" | "PREPARING" | "SHIPPED" | "DELIVERED" | "CANCELLED" | "REFUNDED";
            /** Format: date-time */
            at: string;
        };
        TrackingItem: {
            name: string;
            variantLabel?: string;
            /** Format: int32 */
            quantity: number;
        };
        DashboardResponse: {
            currency: string;
            timeZone: string;
            /** Format: date-time */
            generatedAt: string;
            today: components["schemas"]["Sales"];
            week: components["schemas"]["Sales"];
            toHandle: components["schemas"]["ToHandle"];
            lowStock: components["schemas"]["LowStock"];
        };
        LowStock: {
            /** Format: int64 */
            total: number;
            items: components["schemas"]["LowStockProduct"][];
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
        Sales: {
            /** Format: date-time */
            since: string;
            /** Format: int64 */
            orderCount: number;
            /** Format: int64 */
            revenue: number;
        };
        ToHandle: {
            /** Format: int64 */
            total: number;
            /** Format: int64 */
            awaitingCashOnDelivery: number;
            /** Format: int64 */
            paid: number;
            /** Format: int64 */
            preparing: number;
        };
        /** @description Remboursement demandé par le commerçant. */
        RefundRequest: {
            /** @enum {string} */
            mode: "TRANSFER_FROM_STORE" | "DECLARED_BY_MERCHANT";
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
        };
        /** @description Montants en unités mineures de la devise de la boutique. */
        Pricing: {
            currency: string;
            /** Format: int64 */
            amount: number;
            /** Format: int64 */
            feeAmount: number;
            /** Format: int64 */
            grossAmount: number;
        };
        OpenCharge: {
            /** Format: uuid */
            id: string;
            /** Format: date-time */
            periodStart: string;
            /** Format: date-time */
            periodEnd: string;
            /** Format: int64 */
            grossAmount: number;
            /** Format: int64 */
            feeAmount: number;
            currency: string;
        };
        Usage: {
            /** Format: int64 */
            used: number;
            /** Format: int32 */
            max: number;
        };
        Quotas: {
            products: components["schemas"]["Usage"];
            /**
             * Format: int32
             * @description Absent : pas de plafond
             */
            maxStaff?: number;
        };
        /** @description Abonnement d'une boutique pour le back-office. */
        SubscriptionResponse: {
            /** @enum {string} */
            status: "TRIALING" | "TRIAL_ENDED" | "ACTIVE" | "PAST_DUE" | "PAUSED" | "CLOSED";
            planCode: string;
            planName: string;
            /** Format: date-time */
            trialEndsAt?: string;
            /** Format: date-time */
            currentPeriodStart?: string;
            /** Format: date-time */
            currentPeriodEnd?: string;
            /** Format: date-time */
            graceEndsAt?: string;
            /** Format: date-time */
            pausedAt?: string;
            /** @description La boutique peut payer en ligne ; sinon son essai se prolonge et l'équipe peut enregistrer une période payée hors ligne */
            paymentAvailable: boolean;
            /** @description L'abonnement permet de publier la boutique */
            publishable: boolean;
            pricing?: components["schemas"]["Pricing"];
            openCharge?: components["schemas"]["OpenCharge"];
            quotas: components["schemas"]["Quotas"];
        };
        CheckoutRequest: {
            /** @description Offre affichée ; doit être celle de la boutique */
            planCode?: string;
            /**
             * Format: int64
             * @description Montant affiché au commerçant, frais compris
             */
            expectedGrossAmount?: number;
        };
        /** @description Échéance à payer en ligne. Le jeton ouvre la page de paiement de Paiements, qui donne l'état de la demande et la page de Wave ; les montants sont en unités mineures de la devise. */
        CheckoutResponse: {
            /** Format: uuid */
            chargeId: string;
            /** @description OPEN (à payer), PAID ou CANCELLED (remplacée par une période plus récente) */
            status: string;
            paymentToken: string;
            /** Format: int64 */
            grossAmount: number;
            /** Format: int64 */
            feeAmount: number;
            currency: string;
            /** Format: date-time */
            periodStart: string;
            /** Format: date-time */
            periodEnd: string;
            /**
             * Format: date-time
             * @description Absent tant que l'échéance n'est pas payée
             */
            paidAt?: string;
        };
        /** @description Une offre pour un pays, en unités mineures de sa devise. */
        PublicPlan: {
            code: string;
            name: string;
            /** Format: int32 */
            maxProducts: number;
            /** Format: int32 */
            maxStaff?: number;
            /** Format: int32 */
            periodMonths: number;
            /** @description false : pas de prix dans la devise de ce pays */
            available: boolean;
            currency: string;
            /** Format: int64 */
            amount?: number;
            /** Format: int64 */
            feeAmount?: number;
            /** Format: int64 */
            grossAmount?: number;
        };
        /** @description Ce que montre la page du lien : la période et le prix, rien de la boutique. */
        RenewalPage: {
            planName: string;
            /** Format: date-time */
            periodStart: string;
            /** Format: date-time */
            periodEnd: string;
            paymentAvailable: boolean;
            /** Format: int64 */
            grossAmount?: number;
            /** Format: int64 */
            feeAmount?: number;
            currency?: string;
        };
        RenewalCheckoutRequest: {
            /**
             * Format: int64
             * @description Total vu sur la page ; s'il a changé depuis, le paiement est refusé (409)
             */
            expectedGrossAmount?: number;
        };
        /** @description Facture d'abonnement telle qu'elle se liste. */
        InvoiceSummary: {
            /** Format: uuid */
            id: string;
            number: string;
            /** Format: date-time */
            issuedAt: string;
            /** Format: date-time */
            periodStart: string;
            /** Format: date-time */
            periodEnd: string;
            /** Format: int64 */
            totalAmount: number;
            currency: string;
            pdfAvailable: boolean;
        };
        PromoCodeRequest: {
            code?: string;
            /** @enum {string} */
            kind?: "PERCENT" | "FIXED";
            /** Format: int32 */
            percentOff?: number;
            /** Format: int64 */
            amountOff?: number;
            /** Format: int64 */
            maxDiscountAmount?: number;
            /** Format: int64 */
            minOrderAmount?: number;
            /** Format: date-time */
            startsAt?: string;
            /** Format: date-time */
            endsAt?: string;
            /** Format: int32 */
            maxUses?: number;
            /** Format: int32 */
            maxUsesPerCustomer?: number;
            /** @description Actif dès la création ; true par défaut */
            active?: boolean;
        };
        PromoCodeResponse: {
            /** Format: uuid */
            id: string;
            code: string;
            /** @enum {string} */
            kind: "PERCENT" | "FIXED";
            /** Format: int32 */
            percentOff?: number;
            /** Format: int64 */
            amountOff?: number;
            /** Format: int64 */
            maxDiscountAmount?: number;
            currency: string;
            /** Format: int64 */
            minOrderAmount: number;
            /** Format: date-time */
            startsAt: string;
            /** Format: date-time */
            endsAt?: string;
            /** Format: int32 */
            maxUses?: number;
            /** Format: int32 */
            maxUsesPerCustomer?: number;
            /** Format: int32 */
            usedCount: number;
            active: boolean;
            /** @enum {string} */
            status: "ACTIVE" | "SCHEDULED" | "EXPIRED" | "INACTIVE";
            /** Format: int64 */
            version: number;
            /** Format: date-time */
            createdAt: string;
        };
        PromoDiscount: {
            code: string;
            /** @enum {string} */
            kind: "PERCENT" | "FIXED";
            /** Format: int32 */
            percentOff?: number;
            /** Format: int64 */
            amountOff?: number;
        };
        PromoProblem: {
            /** @enum {string} */
            reason?: "invalid" | "not-started" | "expired" | "min-not-reached" | "exhausted" | "customer-limit";
            /** Format: int64 */
            minOrderAmount?: number;
        };
        /** @description Résultat d'un import, ligne par ligne, identique en simulation et en import réel. */
        ImportReport: {
            dryRun?: boolean;
            /** Format: int32 */
            totalLines?: number;
            /**
             * Format: int32
             * @description produits créés (ou à créer en simulation)
             */
            created?: number;
            /**
             * Format: int32
             * @description produits dont le contenu change
             */
            updated?: number;
            /**
             * Format: int32
             * @description produits déjà conformes au fichier
             */
            unchanged?: number;
            /**
             * Format: int32
             * @description lignes en erreur
             */
            failed?: number;
            /**
             * Format: int32
             * @description lignes valides d'un produit dont une autre ligne est en erreur : le produit n'est pas importé
             */
            skipped?: number;
            /** @description catégories absentes de la boutique, créées avec les produits */
            categoriesCreated?: string[];
            lines?: components["schemas"]["Line"][];
        };
        Line: {
            /**
             * Format: int32
             * @description numéro de ligne dans le fichier (l'en-tête est la ligne 1)
             */
            line?: number;
            /** @description référence lue sur la ligne ; vide si elle manque */
            sku?: string;
            /** @enum {string} */
            status?: "CREATED" | "UPDATED" | "UNCHANGED" | "ERROR" | "SKIPPED";
            errors?: components["schemas"]["Issue"][];
            warnings?: components["schemas"]["Issue"][];
        };
        Issue: {
            /** @description colonne concernée (sku, name, description, price, stock, category, option, value, image) ; null pour la ligne entière */
            column?: string;
            /** @description code stable, que le front traduit */
            code?: string;
            /** @description explication en français */
            message?: string;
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
            /** @description product.conflict ou catalog.quota-reached */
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
        requestBody: {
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
                content?: never;
            };
            /** @description plan.feature-unavailable : l'offre n'inclut pas l'import */
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description catalog.quota-reached ; remaining : produits encore acceptés */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description import.too-large : plus de 2 Mo */
            413: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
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
                content: {
                    "*/*": components["schemas"]["UploadResponse"];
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
    validateCart: {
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
                content: {
                    "*/*": components["schemas"]["PublicProductPage"];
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
            /** @description order.cart-changed (panier recalculé dans cart, y compris quand une autre commande a pris le stock entre-temps) ou order.total-changed (total actuel dans payableAmount) */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PlacedOrderResponse"];
                };
            };
            /** @description order.payment-method-unavailable ou order.idempotency-key-reused */
            422: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PlacedOrderResponse"];
                };
            };
            /** @description order.too-many : réessayer après Retry-After */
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
                content?: never;
            };
            /** @description subscription.not-found */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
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
                content?: never;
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
                content?: never;
            };
            /** @description subscription.not-found */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description subscription.amount-changed, subscription.payment-unavailable, subscription.not-due ou subscription.closed */
            409: {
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
                content?: never;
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
            /** @description URL signée dans Location */
            302: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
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
                content?: never;
            };
        };
    };
    page: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                /** @description Jeton du lien de renouvellement (32 caractères, un point, 22 caractères) */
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
                content?: never;
            };
            /** @description subscription.too-many : réessayer après Retry-After */
            429: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    checkout_1: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                /** @description Jeton du lien de renouvellement (32 caractères, un point, 22 caractères) */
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
                content?: never;
            };
            /** @description subscription.payment-unavailable ou subscription.amount-changed */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description subscription.too-many : réessayer après Retry-After */
            429: {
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
}
