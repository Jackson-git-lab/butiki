# Référencement et partage

## Publié, par boutique

Chaque boutique est servie sur son sous-domaine (`maboutique.butiki.ci`) et a ses propres fichiers :

- `robots.txt` : tout est ouvert, sauf `/panier`, `/commande`, `/paiement`, `/suivi` et `/s/` ; il annonce le plan du site ;
- `sitemap.xml` : accueil, liste des produits, contact, « à propos » s'il est rempli, et une adresse par produit **en vente** ;
- sur chaque page : titre, description, adresse canonique, langue de la boutique, cartes Open Graph et Twitter (photo du produit, sinon bannière ou logo) ;
- données structurées JSON-LD : `Store` sur l'accueil, `Product` avec son `Offer` (prix dans l'unité de la devise, devise de la boutique, disponibilité) et `BreadcrumbList` sur les fiches.

Les fichiers sont rendus à la demande et suivent le cache du catalogue : requêtes vers l'API gardées 60 s, ou invalidées dès que Commerce signale un changement.

## Exclu

- Une boutique en brouillon, suspendue ou fermée : `robots.txt` interdit tout, le plan du site répond 404, les pages sont en `noindex`.
- Les produits brouillon ou archivés : absents du plan du site, la fiche répond 404.
- Panier, commande, paiement, suivi : `noindex` (le jeton d'un lien de suivi est un secret). Résultats de recherche et pages de liste au-delà de la première : `noindex`.

## Vérifier

- `https://maboutique.butiki.ci/robots.txt` et `/sitemap.xml` dans un navigateur.
- [Test des résultats enrichis](https://search.google.com/test/rich-results) sur une fiche produit : `Product` et `BreadcrumbList` sans erreur.
- Lighthouse, catégorie SEO, sur l'accueil et une fiche (`pnpm --filter @butiki/vitrine build`, puis `start`).
- Aperçu d'un lien : le coller dans WhatsApp ou le débogueur de partage de Facebook.

## Partager (back-office)

L'écran « Partager » donne le lien de la boutique et de chaque produit (copier, WhatsApp, Facebook, SMS, partage du téléphone). Chaque canal ajoute `?utm_source=` (`whatsapp`, `facebook`, `sms`). L'affiche A4/A5 encode `https://maboutique.butiki.ci/?utm_source=affiche` ; le QR code est généré dans le navigateur et téléchargeable en PNG ou SVG.
