# Contribuer à Butiki

## Organisation du travail

Le projet avance **ticket par ticket** (T-010, T-011…). Chaque ticket donne :

1. **une branche**, créée depuis `main` : `<type>/t-xxx-sujet-court`
   (ex. `feat/t-013-squelette-back-end-maven-multi-modules`) ;
2. **une pull request** vers `main`, qui reprend le numéro du ticket dans son titre ;
3. **une fusion en squash** une fois la CI verte : un ticket = un commit sur `main`.

`main` est protégée : on n'y pousse jamais directement.

## Messages de commit

[Conventional Commits](https://www.conventionalcommits.org/fr/), rédigés en français :

```
<type>(<portée facultative>): <résumé à l'impératif, en minuscules>

<corps facultatif : le pourquoi, pas le comment>

Refs: T-xxx
```

| Type | Usage |
| --- | --- |
| `feat` | nouvelle fonctionnalité |
| `fix` | correction de bug |
| `docs` | documentation seule |
| `test` | ajout ou correction de tests |
| `refactor` | restructuration sans changement de comportement |
| `chore` | maintenance, dépendances, configuration |
| `ci` | intégration continue |
| `perf` | performance |

Exemples : `feat(identity): ajouter la connexion par OTP SMS`, `ci: mettre en cache les dépendances Maven`.

Les commits sont **signés** (clé SSH) et apparaissent « Verified » sur GitHub.

## Pull requests

- Le titre suit la convention des commits et cite le ticket : `feat: squelette back-end Maven (T-013)`.
- La description reprend la checklist du ticket et explique comment vérifier.
- Une PR reste petite : si elle dépasse un ticket, la découper.

## Style de code

- `.editorconfig` à la racine : UTF-8, fins de ligne LF, 2 espaces (4 pour Java et XML).
- Java : formatage Spotless ; front : ESLint et Prettier.
- Aucun secret dans le dépôt : les variables vont dans `.env` (ignoré), un `.env.example` documente les clés.
