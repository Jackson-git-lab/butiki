# Butiki : identité de marque

Version 1.0 du 2 décembre 2026. Les tokens de couleur vivent dans `packages/ui/src/styles/globals.css`.

## Le nom

**Butiki** vient de « boutique », un mot passé du français au dioula et au bambara. Il se comprend tout de suite en Côte d'Ivoire et dans la zone UEMOA, et se prononce de la même façon partout : bou-ti-ki.

Avant le lancement, il reste trois vérifications :
- la **marque** auprès de l'OAPI (classes 9, 35, 42) ;
- les **noms de domaine** `butiki.ci`, `butiki.com` et `butiki.africa`, ou une variante comme `butiki.shop` ;
- les **comptes** de réseaux sociaux.

Le cahier des charges prévoit des boutiques en sous-domaine (`maboutique.<domaine>`). Ce choix dépend donc du domaine retenu.

## Le logo

Le symbole est un **sac de boutique en papier**. Le rabat safran du haut est le seul élément de couleur chaude. On le retrouve dans les deux points des « i » du logotype. Ce point safran est la signature de la marque.

Le logotype est dessiné en **Bricolage Grotesque Bold** (licence libre SIL OFL), puis vectorisé : aucun fichier SVG ne dépend d'une police.

Les proportions suivent le logotype :
- le corps du sac a la hauteur de l'œil du « u » ;
- l'anse monte jusqu'au sommet du « b » et du « k ».

### Fichiers (`logo/`)

| Fichier | Usage |
|---|---|
| `butiki-logo.svg` | Version principale, sur fond clair |
| `butiki-logo-negatif.svg` | Sur fond indigo |
| `butiki-logo-sombre.svg` | Sur fond sombre (mode sombre) |
| `butiki-logo-noir.svg`, `butiki-logo-blanc.svg` | Une seule couleur : tampon, gravure, fax, impression noir et blanc |
| `butiki-logo-vertical.svg` | Formats carrés : réseaux sociaux, écran de démarrage |
| `butiki-symbole.svg` | Symbole seul, quand le nom est déjà écrit à côté |
| `app-icon*.svg`, `icon-maskable.svg`, `favicon.svg` | Icônes d'application et de navigateur |

Le dossier `icons/` contient les exports PNG et ICO prêts pour le manifeste PWA et le `<head>`.

### Règles

- **Zone de protection :** laisser vide autour du logo un espace égal à la moitié de la hauteur du « u ». Cette marge est déjà incluse dans les fichiers.
- **Taille minimale :** 96 px de large pour le logo horizontal. En dessous, utiliser le symbole seul (16 px minimum).
- **Fonds autorisés :** blanc, gris surface `#F5F5F7`, indigo et encre. Jamais sur une photo chargée : poser alors le logo sur un cartouche blanc.
- **À ne pas faire :** changer les couleurs, déformer, ajouter une ombre ou un dégradé, recomposer le nom dans une autre police, séparer les points safran du logotype, faire pivoter le sac.

## Couleurs

| Rôle | Couleur | Contraste | Règle |
|---|---|---|---|
| Indigo | `#3A2FA8` | 9,8:1 sur blanc | Couleur des actions : boutons principaux, liens, focus |
| Safran | `#E8A10C` | 2,2:1 sur blanc | **Accent seulement** : rabat du sac, points des « i », moments de réussite (boutique publiée). Jamais de texte safran sur blanc, jamais de texte blanc sur safran |
| Encre | `#1D1D1F` | 16,6:1 | Texte principal |
| Gris | `#6E6E73` | 5,1:1 | Texte secondaire |
| Surface | `#F5F5F7` | n/a | Fonds de section et cartes |

### Mode sombre

L'indigo a deux rôles, chacun avec sa valeur :

| Rôle | Clair | Sombre | Contraste en sombre |
|---|---|---|---|
| Fond d'un bouton ou d'un contrôle actif (texte blanc dessus) | `#3A2FA8` | `#5E52DB` | 5,7:1 |
| Texte, icône, lien, symbole du logo sur fond neutre | `#3A2FA8` | `#B3A8FF` | 8:1 sur carte |

L'indigo clair `#B3A8FF` n'est **jamais un fond de bouton** : il est trop pâle et le texte posé dessus perd son contraste. L'indigo n'est **jamais une grande surface** (carte, bandeau) : il reste la couleur des actions.

### Pourquoi l'indigo

- **Il ne ressemble à aucune marque voisine :** ni Orange, ni MTN (jaune), ni Moov, ni Wave (cyan), ni Visa (bleu marine et or), ni Shopify (vert), ni Wix (bleu vif). Un commerçant ne doit pas croire que Butiki est un service de son opérateur.
- **Il ne se confond pas avec les couleurs des états de paiement** (vert, ambre, rouge), qui sont au cœur du produit.
- **Il se lit en plein soleil.** Il atteint le niveau AAA (contraste d'au moins 7:1) avec du texte blanc.
- **Il a une histoire locale.** La teinture indigo appartient au patrimoine textile de l'Afrique de l'Ouest, sans tomber dans le cliché du wax.

Le jaune safran seul a été écarté : un carré jaune avec un symbole noir rappelait trop l'icône de MTN, qui fait aussi du mobile money.

### États

Les états reprennent les statuts de paiement et de commande du cahier des charges.

| État | Texte et fond | Exemples |
|---|---|---|
| Réussite | `#17663A` sur `#E3F4E8` | Payée, livrée |
| Attente | `#7A4E00` sur `#FFF1D6` | En attente de paiement, réservation de 15 minutes |
| Erreur | `#A12020` sur `#FDE7E7` | Échouée, annulée |

Un état n'est **jamais signalé par la couleur seule** : il porte toujours un libellé et une icône.

## Typographie

- **Interface et boutiques :** police système du téléphone. Le cahier des charges l'impose (B.3) : aucun téléchargement, et une lisibilité optimisée par Android et iOS.
- **Bricolage Grotesque :** réservée au logo vectorisé. Pour les grands titres de la landing seulement, un fichier woff2 réduit aux caractères utiles (environ 20 Ko) est envisageable. Décision à prendre en phase landing, selon le budget de poids.
- **Prix :** chiffres à chasse fixe (`tabular-nums`), espace insécable avant « FCFA » : `5 000 FCFA`.

## Ton

On vouvoie. Les phrases sont courtes, au présent, avec des verbes d'action : « Créer ma boutique », « Publier ». Pas de jargon : on dit « paiement reçu », pas « webhook confirmé ». Le ton est chaleureux sans être familier, et on reste précis sur l'argent : prix, frais Wave et carte affichés, sans commission Butiki.

## Moyens de paiement

Wave et Visa sont nommés **en texte** tant que nous n'avons ni leurs chartes graphiques ni accord commercial. Leurs logos ne seront ajoutés qu'avec l'accord écrit de chacun, et uniquement pour indiquer qu'ils sont acceptés.
