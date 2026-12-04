# États de chaque écran

Pour le développement : chaque écran doit prévoir ces états. « Prototype » = visible dans la maquette, avec l'adresse pour le voir.

| Écran | Vide | Chargement | Erreur | Hors connexion | Autres |
|---|---|---|---|---|---|
| Accueil commerçant `#/` | guide de démarrage complet | squelettes des cartes | carte « Données indisponibles, réessayer » | bandeau hors connexion, données en cache | essai, en ligne, en pause |
| Commandes `#/commandes` | « Aucune commande pour l'instant » + partager le lien | squelettes de lignes | message + réessayer | liste en cache, actions mises en file | vues : à traiter, non payées, expédiées |
| Fiche commande `#/commandes/1047` | — | squelette | « Commande introuvable » (prototype : `#/commandes/9999`) | statut modifié envoyé au retour du réseau | risque faible, moyen, élevé ; payée, en attente, échouée |
| Bon de livraison `#/commandes/1047/bon` | — | — | « Commande introuvable » | imprimable sans réseau | payé ou à encaisser |
| Produits `#/produits` | « Ajoutez votre premier produit » | squelettes | message + réessayer | liste en cache | brouillon, épuisé, stock bas |
| Fiche produit `#/produits/p1` | formulaire vide (`#/produits/nouveau`) | envoi des photos avec progression | champ en erreur sous le champ | brouillon gardé sur l'appareil | photo trop lourde, format refusé |
| Paiements `#/paiements` | rien connecté | connexion en cours | clé refusée, compte non vérifié | — | protections à faire (deux étapes, identité) |
| Messages `#/messages` | — | — | — | — | message désactivé, message obligatoire |
| Notifications (cloche) | « Aucune nouvelle notification » | — | — | — | non lues, tout lu |
| Connexion `#/connexion` | — | attente du code | code faux, 5 essais puis attente 15 min, e-mail temporaire refusé | message « pas de connexion » | deux étapes, code de secours |
| Boutique : accueil `#/boutique` | sans bannière, sans vente flash | images en reflet puis fondu | `#/boutique/indisponible` | bandeau, pages déjà vues | 3 modèles, français ou anglais |
| Boutique : produit `#/boutique/produit/p1` | — | reflet des images | `#/boutique/produit/zz` | ajout au panier en local | épuisé, stock bas, option épuisée |
| Boutique : page inconnue `#/boutique/xyz` | — | — | page introuvable avec recherche et idées | — | — |
| Panier `#/boutique/panier` | « Votre panier est vide » | — | stock insuffisant à la validation | panier gardé sur l'appareil | code promo accepté, refusé |
| Paiement `#/boutique/paiement?etat=…` | — | `attente` | `echec`, `expire`, Wave indisponible | « il faudra la connexion pour payer » | `reussi` |
| Application hors connexion `#/hors-ligne` | — | — | — | écran dédié | — |
| Site public `#/site` | — | animation d'ouverture une seule fois | — | — | clair, sombre, mouvement réduit |

Préférences de l'appareil à tester partout : thème clair et sombre, « réduire les animations », « réduire la transparence », « augmenter le contraste », texte agrandi à 200 %.
