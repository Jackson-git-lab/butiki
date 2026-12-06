# Contribuer

- Une branche par sujet depuis `main` (`feat/...`, `fix/...`, `docs/...`), une pull request, fusion en squash.
- Messages de commit au format [Conventional Commits](https://www.conventionalcommits.org/fr/), en français : `feat: ...`, `fix: ...`, `docs: ...`, `test: ...`, `refactor: ...`, `chore: ...`, `ci: ...`.
- Java formaté avec Spotless (`./mvnw spotless:apply`), front avec Prettier.
- Aucun secret dans le dépôt : les valeurs locales vont dans `.env` (ignoré), `.env.example` liste les clés. Installez [gitleaks](https://github.com/gitleaks/gitleaks) : le hook de commit s'en sert pour refuser un secret.
- Signaler une faille : voir [SECURITY.md](SECURITY.md).
