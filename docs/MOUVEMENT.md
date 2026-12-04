# Mouvement et retours au toucher

Inspiré des règles d'Apple (*Designing Fluid Interfaces*) et adapté au web et aux téléphones d'entrée de gamme.

## Principes

1. **Réponse immédiate.** Le retour visuel part à l'appui (`:active`), jamais au relâchement. Aucun délai de tap (`touch-action: manipulation`).
2. **Interruptible.** Aucun écran ne bloque pendant une animation. Un panneau en train de se fermer peut être repris au doigt.
3. **Même chemin à l'aller et au retour.** Un panneau qui arrive par la droite repart par la droite. Un menu s'ouvre depuis le bouton qui l'a déclenché.
4. **Utile seulement.** Une seule animation au chargement d'une page publique ; ailleurs, le mouvement répond à une action.
5. **Rien qui coûte cher.** On n'anime que `transform` et `opacity`.

## Valeurs

| Usage | Durée | Courbe | Remarque |
|---|---|---|---|
| Appui sur un bouton | 150 ms | `--ease-apple` | échelle 0,98 |
| Appui sur une carte produit, un raccourci | 200 ms | `--ease-apple` | échelle 0,985 |
| Ouverture d'un panneau latéral | 400 ms | `--ease-apple` | fermeture 250 ms |
| Retour en place après un glissé | 320 ms | `--ease-apple` | depuis la position actuelle |
| Fermeture après un glissé | 240 ms | `--ease-apple` | animation de sortie coupée |
| Menu, liste déroulante | 150–200 ms | défaut Radix | depuis le bouton |
| Bannières de la boutique | fondu 700 ms, défilement 6 s | — | pause au survol, au focus, onglet caché |
| Apparition au défilement | 700 ms | `--ease-apple` | une fois par section |
| Changement clair ↔ sombre | 280 ms | `--ease-apple` | fondu enchaîné |

`--ease-apple: cubic-bezier(0.32, 0.72, 0, 1)` : départ rapide, arrivée douce, sans rebond.

## Glisser pour fermer

Panneaux latéraux (panier, menu, recherche, filtres) au doigt :

- seuil de 10 px avant de décider la direction ; un glissé vertical laisse défiler la liste ;
- suivi 1:1 vers la fermeture, résistance progressive dans l'autre sens ;
- à la fin, projection de l'élan (`v / 1000 × 0,998 / 0,002`) : si le panneau dépasserait la moitié de sa largeur, il se ferme, sinon il revient.

## Préférences de l'appareil

- **Réduire les animations :** plus de glissements ni de zooms ; fondus de 120 à 150 ms ; bannières arrêtées ; pas de défilement doux.
- **Réduire la transparence :** les barres floutées deviennent pleines.
- **Augmenter le contraste :** bords nets sur les cartes, textes secondaires plus foncés.
