# Design system Butiki

Version 0.2. Paquet : `packages/ui`, publié dans le monorepo sous le nom `@butiki/ui`.

Prototype de l'espace commerçant et galerie de composants : `pnpm dev`.

## Choix techniques

| Sujet | Choix | Pourquoi |
|---|---|---|
| Composants | **shadcn/ui** (style new-york v4), bâti sur **Radix UI** | C'est la référence du marché en React. Accessibilité gérée par Radix (focus, clavier, ARIA). Le code des composants est dans le dépôt, donc entièrement modifiable, sans boîte noire |
| Styles | **Tailwind CSS v4** | Thème centralisé dans des variables CSS. Seul le CSS réellement utilisé est généré |
| Icônes | **Hugeicons** (`@hugeicons/react` et `@hugeicons/core-free-icons`, licence MIT) | Bibliothèque gérée nativement par shadcn/ui. Plus de 4 500 icônes gratuites en style trait arrondi. Seules les icônes importées sont embarquées |
| Notifications | sonner | Choix par défaut de shadcn/ui |
| Recherche ⌘K | cmdk | Choix par défaut de shadcn/ui |

**Pourquoi pas Polaris, le design system de Shopify ?** Sa licence n'autorise une application indépendante de Shopify qu'à condition d'être « dissemblable et visuellement distincte » des produits Shopify. Le brief impose aussi une identité 100 % originale. On reprend donc les **standards d'ergonomie** d'un admin e-commerce, sans copier l'interface de Shopify :
- un fond gris avec des cartes blanches ;
- un en-tête de page avec l'action principale à droite ;
- des listes avec vues filtrées et sélection multiple ;
- une fiche de commande en deux colonnes ;
- un guide de démarrage.

## Direction visuelle : un admin pro, une finition Apple

- **Typographie :** police système (SF Pro sur Apple, Roboto sur Android), aucun téléchargement. Approche resserrée sur les titres, chiffres à chasse fixe pour les montants.
- **Surfaces :** fond « groupé » `#F2F2F7` à la manière d'iOS, cartes blanches sans bordure, ombres très douces. La barre latérale a la couleur du fond, et l'élément actif devient une carte blanche.
- **Matières :** barre du haut et barre d'onglets translucides (flou et saturation), avec un repli opaque si le navigateur ne gère pas le flou.
- **Couleur :** l'indigo Butiki est la seule couleur d'action. Le safran est réservé à la marque. Les états (payé, en attente, échoué…) ont des couleurs douces, toujours avec une icône et un libellé.
- **Mouvement :** pression visible au toucher (`scale 0,98`), courbe de feuille iOS sans rebond, animations réduites si l'utilisateur le demande.
- **Mobile d'abord :**
  - barre d'onglets en bas, avec « Plus » qui ouvre le menu complet ;
  - champs de 44 px de haut et texte de 16 px (pas de zoom automatique sur iOS) ;
  - barre « Enregistrer » flottante au-dessus des onglets.

## Thème

Le thème est dans `src/styles/globals.css`. Ce sont des variables CSS au format shadcn/ui, plus celles propres à Butiki :

| Variables | Rôle |
|---|---|
| `--background`, `--card`, `--foreground`, `--muted-foreground`, `--border`, `--input` | Surfaces et texte |
| `--primary` | Fond des boutons et contrôles actifs : `#3A2FA8` en clair, `#5E52DB` en sombre, toujours avec du texte blanc |
| `--primary-ink` (classe `text-primary-ink`) | Indigo en texte, icône ou logo : `#3A2FA8` en clair, `#B3A8FF` en sombre. Ne jamais écrire `text-primary` |
| `--ring` | Contour de focus |
| `--success`, `--warning`, `--danger`, `--info` et leurs versions `-soft` | États métier |
| `--safran`, `--safran-soft` | Marque |
| `--radius` (12 px) | Rayons dérivés : sm 8, md 10, lg 12, xl 16, 2xl 20 |
| `--shadow-card`, `--shadow-pop` | Élévation |
| `--ease-apple` | Courbe d'animation |

Le mode sombre s'active avec la classe `.dark` sur `<html>`. Le composant `ThemeToggle` (`theme-toggle.tsx`), dans la barre du haut, propose trois choix : Automatique (réglage du système), Clair ou Sombre. Le choix est retenu sur l'appareil (`localStorage`, clé `butiki-theme`), et un petit script dans `index.html` l'applique avant l'affichage pour éviter un éclair de couleur.

## Composants

**De shadcn/ui** (`src/components/ui/`), adaptés au thème et traduits en français :
- alert, avatar, badge, breadcrumb, button, card, checkbox, command, dialog, dropdown-menu ;
- empty, field, input, input-group, kbd, label, popover, progress, radio-group, scroll-area ;
- select, separator, sheet, sidebar, skeleton, sonner, spinner, switch, table, tabs ;
- textarea, toggle, toggle-group, tooltip.

**Propres à Butiki :**

| Composant | Rôle |
|---|---|
| `admin-shell` | Coque de l'espace commerçant : barre latérale, barre du haut avec recherche ⌘K, onglets du bas sur mobile |
| `commerce` | `OrderStatusBadge` et `PaymentStatusBadge` (statuts du cahier des charges ; le statut « Payée » s'affiche « À préparer » car le paiement a sa propre pastille), `Price` (FCFA), `PageHeader`, `MetricCard` (affiche « – » s'il n'y a pas encore de donnée) |
| `image-uploader` | Photos d'un produit, 8 au plus : la première est la photo principale. Ajout par sélection ou dépôt, compression sur l'appareil (1 600 px, WebP) pour les connexions lentes, ordre changé par glisser-déposer ou par le menu de chaque photo (utilisable au clavier et au lecteur d'écran) |
| `product-gallery` | Galerie de la page produit côté client : on fait glisser les photos au doigt, miniatures sur ordinateur, flèches du clavier, affichage plein écran sur fond noir avec la description de chaque photo |
| `logo` | `Logo` et `LogoMark`, générés depuis `docs/brand` |
| `notice-bar` | Bandeau pleine largeur sous la barre du haut (essai gratuit, compte en pause) : le texte dit ce qui se passe, le bouton dit quoi faire |
| `theme-toggle` | Choix Automatique, Clair ou Sombre, retenu sur l'appareil |

**Ajouts par rapport à shadcn/ui :**
- **bouton :** tailles `xl`, pression au toucher, ombre interne sur le bouton principal ;
- **badge :** variantes `neutral`, `success`, `warning`, `danger`, `info` ;
- **alerte :** variantes `warning` et `info` ;
- **mobile :** champs et menus plus hauts sur mobile.

## Ajouter un composant shadcn/ui

Depuis `packages/ui` :

1. Lancez `npx shadcn@latest add <composant>`.
2. Vérifiez que les icônes Lucide sont remplacées par Hugeicons (`iconLibrary: "hugeicons"`).
3. Vérifiez que les imports pointent vers `../../lib/utils`.

## Écrans du prototype

| Écran | Adresse | Contenu |
|---|---|---|
| Site public | `#/site` | Page d'accueil de Butiki pour les commerçants : ouverture en scène (titre, puis la même boutique d'exemple sur ordinateur et téléphone, une seule animation au chargement), les 10 pays Wave, 3 étapes, galerie des 3 modèles sur fond sombre, écran de paiement réel, grille de fonctions, « La confiance au cœur de chaque vente » (Google, vendeurs vérifiés, fausses commandes, signalements), encaissement direct sur le compte du commerçant, fonctions, « Pensé pour ici », 3 offres, questions fréquentes, dernier appel. Aucun témoignage ni chiffre inventé. Les pages Aide et légales (`#/site/cgu`…) sont signalées « à rédiger » |
| Site : exemples | `#/site/exemples` | Les 3 boutiques de démonstration, marquées « Exemple », sur ordinateur et téléphone, avec « Visiter l'exemple » qui ouvre la boutique dans le bon modèle |
| Site : tarifs | `#/site/tarifs` | Les 3 offres, tableau comparatif (une offre à la fois sur mobile), questions de facturation |
| Site : centre d'aide | `#/site/aide`, `#/site/aide/connecter-wave` | Recherche, 6 rubriques, 10 articles pas à pas, contact de l'assistance |
| Site : textes légaux | `#/site/cgu`, `#/site/confidentialite`, `#/site/mentions` | Projets de textes (loi n° 2013-450 sur les données personnelles, ARTCI, loi n° 2013-546 sur les transactions électroniques), marqués « Projet, pas encore valable » avec les informations à compléter surlignées |
| Connexion | `#/connexion` | « Continuer avec Google » (bouton conforme à la charte Google), e-mail ou téléphone avec code, puis validation en deux étapes si elle est activée (application ou SMS, codes de secours). La fenêtre de Google est remplacée par un cadre « Prototype » : le prototype n'imite pas les écrans de Google |
| Création de boutique | `#/bienvenue`, `#/inscription` | D'abord le compte, comme sur Shopify : Google, e-mail ou téléphone. Puis 8 étapes, une question par écran : vérification du numéro, code SMS, nom et adresse (disponibilité vérifiée), catégorie, modèle, logo et couleur, premier produit, moyens de paiement. Puis « Votre boutique est prête » |
| Accueil | `#/` | Salutation avec la date et le résumé du jour, raccourcis, guide de démarrage avec anneau de progression, indicateurs avec courbe des 7 jours, graphique des ventes, aperçu vivant de la boutique (modèle et couleur choisis), dernières commandes, tâches à traiter |
| Commandes | `#/commandes`, `#/commandes/1048`, `#/commandes/nouvelle` | Liste avec vues, recherche, filtre et export, risque moyen ou élevé signalé ; analyse du risque sur la fiche (raisons, conseil, appeler pour confirmer, bloquer le numéro) ; fiche commande avec action suivante, paiement et historique ; création à la main d'une commande prise par téléphone ou WhatsApp |
| Clients | `#/clients` | Liste (un client = un numéro), recherche, fiche avec historique d'achat, appel et WhatsApp |
| Statistiques | `#/statistiques` | Ventes encaissées, commandes, panier moyen, visites ; ventes par jour (graphique avec valeur au survol ou au clavier, et vue tableau) ; produits les plus vendus ; moyens de paiement |
| Marketing | `#/marketing` | Codes promo (pourcentage, montant, livraison offerte, minimum, limite), partage de la boutique et des produits, référencement (titre, description, aperçu Google, plan du site) |
| Apparence | `#/apparence` | Publication et dépublication, choix du modèle (Élégance, Marché, Galerie), logo, couleur, phrase d'accueil, **publicités de la boutique** (bannières défilantes avec date de fin, emplacements promo, bandeau défilant, vente flash avec date de fin : ajouter, modifier, masquer, ordonner, supprimer), pages « À propos » et « Contact », adresse Butiki et domaine personnalisé (Pro) |
| Livraison | `#/livraison` | Zones et frais par commune, livraison offerte dès un montant, retrait à la boutique, paiement à la livraison |
| Bon de livraison | `#/commandes/1047/bon` | Format A6 à coller sur le colis : client, téléphone, commune, repère, articles, montant à encaisser en grand (ou « Déjà payé »), QR code du suivi. Depuis la fiche commande |
| Affiche QR | `#/affiche` | A4 « Scannez pour commander » dans la police du modèle, claire ou sombre, avec les moyens de paiement. Depuis Marketing, Partage |
| Hors connexion | `#/hors-ligne` | Écran de l'application installée sans réseau : ce qui reste consultable, réessayer |
| Messages | `#/messages` | Tous les SMS, WhatsApp et e-mails : à vos clients (accusé de réception obligatoire, paiement, expédition, livraison, code), à vous (nouvelle commande, stock, code, nouvel appareil, identité, fin d'essai, facture d'abonnement en e-mail), offres (seulement avec l'accord du client, STOP). Aperçu, nombre de caractères et de SMS, texte limité à l'alphabet des SMS pour ne pas tripler le coût |
| Paramètres | `#/parametres` | Boutique, **informations légales du vendeur** (obligatoires pour publier), conditions acceptées (signature électronique), notifications, équipe (employés, offres Pro et Business), **sécurité du compte** : moyens de connexion (Google, e-mail, téléphone vérifié), validation en deux étapes, vérification d'identité (pièce et photo du visage), appareils connectés, activité de connexion avec tentatives refusées, mise en garde contre l'hameçonnage |
| Produits | `#/produits`, `#/produits/nouveau`, `#/produits/p4` | Liste avec vues (en vente, brouillons, stock bas, épuisés), recherche, catégories, import CSV (Pro). Fiche produit : nom, description (1 000 caractères), photos, prix et prix barré, options (3 au plus, par exemple Taille × Coloris) avec prix et stock par variante, caractéristiques, stock et seuil d'alerte, aperçu de la carte dans la boutique, bouton « Voir comme un client » |
| Boutique : cadre | toutes les pages `#/boutique/…` | Bandeau défilant (messages du commerçant et livraison offerte, en pause au survol), en-tête propre à chaque modèle (Élégance : nom centré, transparent sur la bannière ; Marché : grande recherche, ville de livraison, panier avec montant, rangée de rayons ; Galerie : méga-menu « Boutique » avec rayons et emplacements promo), favoris avec pastille, panier qui rebondit à l'ajout, menu latéral avec vignettes, recherche sans accents avec suggestions et rayons, mini-panier avec progression vers la livraison offerte et « Complétez votre panier », pied de page avec inscription aux nouveautés par SMS (accord explicite, STOP pour arrêter) |
| Boutique : accueil | `#/boutique` | Trois mises en page distinctes, toutes avec des espaces publicitaires. **Élégance** : bannière plein écran en fondu avec zoom lent, nouvelle collection en rangée, bloc éditorial, rayons en grandes images, emplacement promo pleine largeur, vente flash, incontournables. **Marché** : carrousel arrondi et 2 emplacements promo, rayons en pastilles, vente flash, arrivages avec ajout en un geste et sélecteur de quantité, 2 emplacements promo, petits prix. **Galerie** : panneau de bannières avec compteur, mosaïque des rayons, onglets Nouveautés / Promotions, 2 emplacements promo, vente flash, histoire. Partout : vus récemment, engagements, question sur WhatsApp, aperçu rapide. Les brouillons n'y apparaissent pas |
| Boutique : rayon | `#/boutique/collection`, `#/boutique/collection/Bijoux` | Tri (nouveautés, prix, promotions), filtres (prix, coloris avec pastilles, taille, en promotion, disponibles), panneau « Filtrer et trier » sur mobile, cartes du modèle choisi, badges Nouveau, réduction, épuisé, deuxième photo et ajout rapide au survol, aperçu rapide |
| Boutique : page produit | `#/boutique/produit/p1` | Galerie de photos, titre dans la police du modèle, favori, prix et réduction, état du stock, coloris en pastilles de vraie couleur, tailles avec guide des tailles, quantité, « Ajouter au panier » (ouvre le mini-panier) et « Acheter maintenant », blocs dépliables (caractéristiques, livraison et retours, paiement), partage, « Vous aimerez aussi » en rangée, vus récemment. Épuisé : demande de retour en stock sur WhatsApp |
| Boutique : panier | `#/boutique/panier` | Quantités limitées au stock, retrait d'un article, sous-total, panier vide |
| Boutique : achat en 3 écrans | `#/boutique/commande`, `#/boutique/commande/paiement`, `#/boutique/paiement?etat=…` | 1. Livraison (nom, téléphone avec l’indicatif du pays, livraison ou retrait, commune, quartier, repère). 2. Paiement (seulement les moyens connectés ; Wave masqué s'il est indisponible). 3. Résultat : ouverture de Wave, attente avec compte à rebours de 15 min et QR code sur ordinateur, carte, réussi, échoué (panier conservé), délai dépassé |
| Boutique : suivi | `#/boutique/suivi/exemple` | Étapes de la commande, articles, adresse, appeler ou écrire sur WhatsApp |
| Boutique : conditions de vente | `#/boutique/conditions` | Construites à partir des réglages : le vendeur (art. 5), les prix et la livraison (art. 6), les étapes de commande et l'accusé de réception (art. 21 et 22), le paiement, la responsabilité du vendeur (art. 7), les codes promo et leurs conditions (art. 11), les données et les SMS (art. 14, 15 et 40), le litige (art. 8) |
| Boutique : signaler | `#/boutique/signaler` | Formulaire envoyé à Butiki (pas à la boutique) : rien reçu, produit différent ou contrefait, usurpation, produit interdit. Rappelle que l'argent va au vendeur et oriente vers Wave ou la banque |
| Boutique : page introuvable | `#/boutique/xyz` | « 404 » décoratif dans la police du modèle, recherche, idées du moment |
| Boutique : indisponible | `#/boutique/indisponible` | Maintenance ou boutique en pause : rassurant (commandes et paiements en sécurité), réessayer |
| Boutique : favoris | `#/boutique/favoris` | Produits gardés sur l'appareil, sans compte obligatoire, état vide avec lien vers la boutique |
| Boutique : compte client | `#/boutique/compte` | Facultatif : connexion par téléphone et code SMS, commandes, adresse enregistrée. On peut toujours commander en invité |
| Boutique : autres pages | `#/boutique/bientot`, `#/boutique/a-propos`, `#/boutique/contact`, `#/boutique/livraison-retours` | « Ouvre bientôt » (ce que voient les clients pendant l'essai), À propos, Contact, Livraison et retours |

Pas d'avis clients : ils ne sont pas dans le cahier des charges, et des avis d'exemple seraient de faux témoignages.

Dans la boutique, une barre « Aperçu » rappelle au commerçant qu'il regarde sa boutique avec des données d'exemple. Son bouton « Simuler » permet de voir chaque situation : Wave ou carte connectés, paiement à la livraison, Wave indisponible, boutique publiée. Sur l'écran d'attente, un cadre en pointillés marqué « Prototype » remplace la réponse de Wave ou de la banque. La couleur choisie à la création de la boutique remplace l'indigo de Butiki dans la boutique.
| Paiements | `#/paiements` | Avant d'encaisser en ligne : validation en deux étapes et identité envoyée (comme Shopify pour ses paiements). Connexion du compte Wave Business et du compte marchand carte du commerçant (l'argent arrive directement chez lui), paiement à la livraison, historique des transactions |
| Offre et facturation | `#/offres` | 3 offres du cahier des charges, paiement de l'abonnement par Wave ou carte, avec les états en attente, réussi et échoué |

Pendant l'essai, un bandeau rappelle les jours restants sur tous les écrans de l'espace commerçant. Il disparaît une fois l'offre payée.

## Installation, partage et langues

- **Application installable :** manifeste, icônes 192 et 512 px (dont une version « maskable » pour Android), icône Apple, raccourcis (commandes à préparer, ajouter un produit, nouvelle commande). Carte « Butiki sur votre écran d'accueil » sur l'accueil, que l'on peut masquer.
- **Aperçu de partage :** carte WhatsApp (image, titre, description, adresse) dans Marketing, Partage ; balises og: dans la page. Pour chaque produit, une image de statut WhatsApp 1080 × 1920 générée dans la police et la couleur du modèle, à enregistrer.
- **Anglais :** la boutique côté client passe en anglais en Ouganda, en Gambie et en Sierra Leone (montants « 30,000 UGX »), ou par le menu « Simuler ». Dans le prototype, un dictionnaire traduit le texte affiché ; en production, chaque texte aura une clé de traduction. L'espace commerçant (avec la création de compte et la connexion) suit la même règle : anglais par défaut dans ces trois pays, et un choix « Langue de l’espace commerçant » dans Paramètres, indépendant de la langue de la boutique. Les noms des langues restent dans leur propre langue (« Français », « English »). Les textes bruts des SMS ne sont pas traduits dans la maquette : leurs modèles par langue viendront du serveur (voir `docs/DEVELOPPEMENT.md`). L’administration Butiki reste en français.

## Règles de design Apple appliquées

Voir [MOUVEMENT.md](MOUVEMENT.md) : retour à l'appui, glisser pour fermer les panneaux avec élan et résistance, même chemin à l'aller et au retour, menus qui partent de leur bouton, fondu au changement de thème, mouvement réduit en fondus (plus de glissements), transparence réduite, contraste élevé, approche des caractères selon la taille.

Autres livrables pour les développeurs : [TON-ET-LEXIQUE.md](TON-ET-LEXIQUE.md), [ETATS-DES-ECRANS.md](ETATS-DES-ECRANS.md), [PLAN-DE-TEST.md](PLAN-DE-TEST.md).

## Conformité juridique (Côte d'Ivoire)

Référence : loi n° 2013-546 du 30 juillet 2013 relative aux transactions électroniques (chapitre VII, articles 36 à 39, sur loidici.biz ; texte complet publié par l'ONUDC). À faire valider par un juriste, et à adapter dans chaque pays.

| Article | Ce que dit la loi | Dans la maquette |
|---|---|---|
| 5 | Identité du vendeur accessible en permanence | Paramètres, Informations légales ; page « Conditions de vente » de la boutique ; publication bloquée sans ces informations |
| 6 | Prix clairs, taxes et livraison précisées | « Taxes comprises, livraison en plus » sur chaque fiche ; frais par commune dans les conditions |
| 7 | Vendeur responsable de plein droit, même avec un livreur | Conditions de vente et CGU |
| 10, 11 | Publicité identifiable, conditions des promotions accessibles | Champ « Conditions de l'offre » des bannières, affiché sous la bannière ; codes promo dans les conditions |
| 14, 15 | Pas d'offre par SMS sans accord préalable, STOP gratuit | Case décochée au paiement, inscription aux nouveautés, onglet Offres des Messages |
| 21, 22 | Étapes de la commande, correction possible, accusé de réception | Récapitulatif et « Modifier » avant de payer, phrase d'acceptation des conditions, SMS « Commande enregistrée » obligatoire |
| 36 à 39 | Signature électronique : procédé fiable d'identification ; personne n'est obligé de signer électroniquement | Acceptation des CGU depuis un compte vérifié, version et date conservées (Paramètres) ; version papier sur demande |
| 40 | Conservation dix ans, sans modification | CGU, confidentialité, conditions de vente, facture |

## Comptes et lutte contre la fraude

Sur le modèle de Shopify, adapté à l'Afrique de l'Ouest où l'arnaque la plus courante est la fausse commande payée à la livraison, et la boutique qui encaisse puis disparaît.

| Risque | Protection | Où |
|---|---|---|
| Vol de compte | Connexion avec Google, codes à usage unique, 5 essais puis attente, validation en deux étapes, alertes de nouvel appareil, déconnexion à distance | Connexion, Paramètres |
| Hameçonnage | Rappel que Butiki ne demande jamais de code, de code secret Wave ni de clé API | Paramètres, connexion, paiement côté client, signalement |
| Boutiques jetables | Un numéro vérifié par compte, un seul essai par numéro, e-mails temporaires refusés | Inscription |
| Vendeur escroc | Identité vérifiée (pièce et visage) avant d'encaisser en ligne, signaux de risque (même appareil qu'une boutique suspendue, prix anormalement bas, photos copiées), suspension avec motif | Paramètres, Paiements, Administration |
| Client trompé | « Vendeur vérifié par Butiki » seulement après une vraie vérification, « Signaler cette boutique » dans chaque pied de page | Boutique |
| Fausses commandes | Analyse du risque (premier achat à la livraison, montant élevé, livraisons refusées ailleurs, paiement refusé), appel de confirmation, blocage du numéro pour le paiement à la livraison | Commandes, paiement côté client |

Dans le prototype, le menu « Simuler » de la boutique permet d'afficher « Vendeur vérifié ». Les codes faux se simulent avec 000000, un numéro déjà utilisé avec un numéro finissant par 0000.

## Boutique côté client : trois modèles premium

Chaque modèle a sa typographie, ses angles et sa mise en page ; la couleur du commerçant reste la seule couleur d'action.

| Modèle | Pour | Titres | Angles | Signature |
|---|---|---|---|---|
| Élégance | Mode, beauté, bijoux | Bodoni Moda (sérif de magazine) | Nets (0 à 2 px) | Bannière plein écran, en-tête transparent qui devient plein au défilement, cartes portrait 4:5 |
| Marché | Alimentation, épicerie | Bricolage Grotesque | Très arrondis | Recherche en avant, panier avec montant, ajout en un geste puis sélecteur de quantité |
| Galerie | Maison, artisanat, tout produit | Manrope | Arrondis | Panneau clair, mosaïque des rayons, onglets de sélection |

Les polices sont livrées avec la boutique (fontsource), sans appel à un service externe. Les panneaux (panier, recherche, aperçu rapide) reprennent le modèle.

**Animations légères et utiles** (toutes coupées avec « réduire les animations ») : fondu des bannières et zoom lent, barre de progression de la bannière, apparition des sections au défilement, image qui s'agrandit au survol, deuxième photo au survol, cœur qui pulse au favori, pastille du panier qui rebondit, reflet pendant le chargement des images. Les carrousels s'arrêtent au survol, au focus, quand l'onglet est caché, et ont un bouton pause.

**Publicités :** ce sont les promotions du commerçant lui-même (pas de régie, pas de publicité de tiers). Une bannière avec une date de fin disparaît d'elle-même ; la vente flash n'apparaît que si elle est programmée, et son compte à rebours suit la date choisie dans Apparence.

**Pays :** Butiki suit les 10 pays où Wave fonctionne (Sénégal, Côte d'Ivoire, Ouganda, Gambie, Mali, Burkina Faso, Sierra Leone, Guinée, Niger, Cameroun). Le pays choisi à la création de la boutique règle l'indicatif (+221, +225…), le format des numéros, la monnaie, la ville et les zones de livraison d'exemple. Le menu « Simuler » de l'aperçu permet aussi de changer de modèle.

## Administration de la plateforme et support

| Écran | Adresse | Contenu |
|---|---|---|
| Tableau de bord | `#/admin` | Résumé, boutiques actives, volume d'affaires, commandes, conversion ; à traiter (vérifications, boutiques signalées, validations, écarts) ; incidents des prestataires ; volume par boutique ; boutiques par statut |
| Boutiques | `#/admin/boutiques`, `#/admin/boutiques/b6` | Liste par statut, fiche : informations, dernières commandes, journal ; valider, suspendre, réactiver avec motif obligatoire |
| Vérifications | `#/admin/verifications` | Identités à examiner avec les signaux de risque, points de contrôle, valider ou refuser avec motif (le refus suspend le paiement en ligne) ; déjà traitées |
| Modération | `#/admin/moderation` | Boutiques signalées par les clients (classer ou examiner), produits signalés (retirer ou rejeter avec motif), liste des produits interdits |
| Paiements | `#/admin/paiements` | Rapprochement des statuts avec Wave et le prestataire carte. Aucun fonds détenu, aucun reversement |
| Offres et tarifs | `#/admin/offres` | Prix des offres et durée de l'essai, modifiables avec motif |
| Utilisateurs internes, Journal | `#/admin/equipe`, `#/admin/journal` | Rôles ADMIN et SUPPORT ; qui a fait quoi, quand, avec le motif |
| Vue support | `#/support` | Recherche par téléphone, numéro de commande ou boutique, fiches en lecture seule, bandeau « Lecture seule » permanent |

## Vérifications faites

**Audit du 3 décembre 2026, après la refonte premium de la boutique,** sur 93 adresses (boutique et espace commerçant en anglais, imprimés, pages d’erreur, site, exemples, connexion et création de compte, espace commerçant, boutique côté client dans ses 3 modèles, favoris, signalement, conditions de vente, messages, administration avec vérifications d’identité, support), à 320, 390, 768, 1 024 et 1 440 px, en clair et en sombre : 0 violation axe, aucun débordement, aucune erreur console, aucune faute de typographie française détectée (espaces insécables, guillemets, apostrophes), cibles tactiles de 24 px au moins. Plus les dialogues et panneaux ouverts (codes promo, zones, invitation, fiche client, mini-panier, suspension avec motif, modération).

Test final automatisé (Chrome et Playwright) sur 16 adresses du prototype : accueil, commandes, vues filtrées, 4 fiches commande, produits, ajout de produit, écran à concevoir, galerie, page introuvable et commande inexistante.

| Contrôle | Portée | Résultat |
|---|---|---|
| Débordement horizontal, texte hors écran ou coupé | 7 largeurs : 320, 360, 390, 768, 1 024, 1 280 et 1 440 px | Aucun |
| axe-core (WCAG 2.2 AA et bonnes pratiques) | Mobile et bureau, clair et sombre, 52 pages | 0 violation |
| Focus clavier visible | 45 tabulations sur 3 écrans | Partout |
| Zones tactiles de 24 px minimum | 320 et 390 px | Respectées. Les cases à cocher ont une zone élargie à 28 px, vérifiée au toucher |
| Erreurs et avertissements console | Développement et production | 0 |
| Titre d'onglet propre à chaque page | Toutes les adresses | Oui |

**Parcours vérifiés :**
- les 3 modèles de boutique, sur ordinateur et sur mobile ;
- création de compte avec Google, puis numéro déjà utilisé refusé ; e-mail temporaire refusé ; 5 codes faux puis blocage ;
- validation en deux étapes activée, puis demandée à la connexion avec Google ; Paiements bloqué tant que l'identité n'est pas envoyée ;
- identité validée dans l'administration, puis « Vendeur vérifié par Butiki » dans la boutique ; commande à risque élevé et numéro bloqué ;
- favoris, vus récemment, aperçu rapide, guide des tailles, recherche sans accents (« epicerie » trouve l'épicerie) ;
- une bannière modifiée dans Apparence apparaît aussitôt sur l'accueil ;
- changement de pays (Sénégal : +221 partout) ;
- export CSV réel des commandes ;
- filtre par moyen de paiement et vues « À traiter » ;
- passage de « À préparer » à « Expédiée » puis « Livrée » ;
- annulation avec confirmation (remboursement si le client a payé en ligne) ;
- recherche ⌘K ;
- validation du formulaire produit, y compris un prix barré inférieur au prix ;
- menu mobile qui se referme, barre « Enregistrer » au-dessus des onglets ;
- ajout d'une photo à un produit, total du stock égal à la somme des variantes ;
- galerie : glisser au doigt, miniatures, flèches du clavier, plein écran, retour du focus à la fermeture ;
- choix d'une option, quantité et ajout au panier côté client ;
- achat complet dans la boutique : panier, erreurs du formulaire de livraison, paiement Wave refusé puis réessayé, délai dépassé, paiement accepté (panier vidé), suivi, Wave indisponible ;
- code promo refusé puis accepté, frais de la commune choisie, total exact (articles − remise + livraison) ;
- compte client par SMS, coordonnées préremplies à la commande ;
- création d'un code promo, modification d'une zone de livraison, invitation d'un employé ;
- suspension d'une boutique avec motif obligatoire, retrait d'un produit signalé, revérification d'un écart de paiement, inscription au journal ; aucune action possible dans la vue support.

Boutique : 18 écrans vérifiés à 390 et 1 440 px, en clair et en sombre (72 pages). 0 violation axe, aucun débordement, aucune erreur console.

Pages produit (fiche commerçant et page client, existantes, nouvelles et introuvables) : 0 violation axe, aucun débordement et aucune erreur console, à 390 et 1 440 px, en clair et en sombre.

**Cohérence des données :** tous les chiffres d'exemple sont calculés à partir d'une seule source (`playground/data.ts`). Les lignes des commandes reprennent les prix et les photos du catalogue, la livraison suit les zones (offerte dès 30 000 FCFA). Les compteurs, les totaux, les clients, les statistiques et les transactions concordent d'un écran à l'autre.

## Pas encore fait

- **Tests sur appareil réel.** Un vrai Android d'entrée de gamme, en 3G simulée.
- **Textes légaux :** les projets doivent être relus et complétés par un juriste (informations de la société, déclaration à l'ARTCI, durées de conservation, responsabilité, juridiction).
- **Limites du prototype :** une commande créée à la main ou un import CSV ne s'ajoutent pas aux listes d'exemple ; c'est indiqué à l'écran.
- **Vitrine :** la vitrine aura son propre budget de poids, moins de 150 Ko de JavaScript, à mesurer.
- **Tests automatisés des composants.** Vitest et Testing Library.
