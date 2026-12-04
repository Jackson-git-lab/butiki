# Ton et lexique de Butiki

Comment Butiki parle, en français et en anglais. Les textes sont un élément du design : ils doivent être reconnaissables, toujours les mêmes, et utiles.

## Le ton

- **Direct et chaleureux.** On parle au commerçant comme un collègue compétent : « Vos commandes à préparer », pas « Gestion des commandes en attente de traitement ».
- **Concret.** Un chiffre, un lieu, une action : « Livraison à Cocody sous 24 h », pas « Livraison rapide ».
- **Sans jargon.** Jamais « SKU », « checkout », « onboarding », « dashboard », « KYC » dans l'interface. Ces mots restent dans le code.
- **Honnête.** Pas de faux chiffres, pas de faux témoignages, pas d'urgence inventée. Une vente flash a une vraie date de fin.
- **Calme dans les erreurs.** Dire ce qui s'est passé et quoi faire, sans s'excuser et sans dramatiser : « Le paiement n'a pas abouti. Rien n'a été prélevé. Réessayez ou payez à la livraison. »
- **Vouvoiement** partout, côté commerçant comme côté client.

## Règles d'écriture

| Règle | Oui | Non |
|---|---|---|
| Un bouton dit ce qu'il fait | Ajouter au panier, Publier, Enregistrer | OK, Valider, Soumettre |
| La même action garde le même nom | Publier → « Boutique publiée » | Publier → « Mise en ligne effectuée » |
| Phrase courte, verbe d'action | Ajoutez une photo | Il est recommandé d'ajouter une photo |
| Pas de majuscules décoratives | Livraison et retours | LIVRAISON ET RETOURS |
| Typographie française | « », espace insécable avant : ; ? ! % | " ", espace normale |
| Montants avec la monnaie du pays | 15 000 FCFA, 50 000 UGX | 15000F |
| Numéros avec l'indicatif | +225 07 00 00 00 00 | 0700000000 |
| SMS : alphabet GSM seulement | apostrophe droite, « commande 1049 » | ’, n°, ê (coût multiplié par 2 ou 3) |

## Lexique

| Concept | Français (interface) | English | À ne pas dire |
|---|---|---|---|
| Ce que vend le commerçant | produit | product | article (sauf dans le panier), SKU |
| Une version d'un produit | option (Taille, Coloris) | option (Size, Colour) | variante |
| Commande du client | commande | order | checkout, transaction |
| Mettre la boutique en ligne | publier | publish | activer, déployer |
| Arrêter temporairement | mettre en pause | pause | désactiver |
| Paiement à la réception | paiement à la livraison | cash on delivery | COD, contre-remboursement |
| Commande payée confirmée | paiement confirmé | payment confirmed | transaction validée |
| Message après commande | accusé de réception | order confirmation | notification |
| Vérification du vendeur | vérification d'identité | identity check | KYC |
| Badge de confiance | Vendeur vérifié par Butiki | Seller verified by Butiki | Certifié, Officiel |
| Livraison offerte | livraison offerte | free delivery | livraison gratuite (accepté), offert |
| Le site du commerçant | boutique | shop | site, store (FR) |
| Les pages de la boutique | rayon | category | collection |
| Promotion du commerçant | code promo, vente flash, bannière | promo code, flash sale, banner | publicité de tiers |
| Accès supplémentaire au compte | validation en deux étapes | two-step verification | 2FA, MFA |

## Formulations types

- **Vide :** « Aucune commande pour l'instant. Partagez le lien de votre boutique pour recevoir les premières. » (toujours une action)
- **Succès :** « Produit ajouté », « Boutique publiée » (le nom de l'action, au participe)
- **Erreur de champ :** sous le champ, une phrase qui dit comment corriger : « Le numéro doit avoir 10 chiffres. Exemple : 07 00 00 00 00 »
- **Confirmation destructive :** titre en question, conséquence, bouton qui nomme l'action : « Supprimer ce produit ? Il disparaît de la boutique. [Supprimer] »
- **Sécurité :** toujours rappeler que Butiki ne demande jamais un code.
