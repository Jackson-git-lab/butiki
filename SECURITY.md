# Sécurité

## Signaler une faille

Merci de ne pas ouvrir d'issue publique. Utilisez le bouton **Report a vulnerability** de l'onglet
[Security](https://github.com/Jackson-git-lab/butiki/security) du dépôt : le signalement reste privé.

Indiquez ce qui est touché, comment reproduire et l'impact possible. Je réponds sous 7 jours.
Seule la branche `main` reçoit des correctifs.

## Ce qui protège le dépôt

- **Secrets** : aucun secret n'est versionné (`.env` est ignoré). gitleaks vérifie chaque commit en local
  (hook `.githooks/pre-commit`, activé par `pnpm install`) et tout l'historique en CI.
- **Dépendances** : Dependabot propose chaque semaine les mises à jour Maven, npm, GitHub Actions et Docker.
  Trivy bloque la CI si une faille HIGH ou CRITICAL corrigeable touche une dépendance npm ou Maven.
- **Images** : Trivy analyse les images Docker ; une image de production qui contient une faille critique
  corrigeable n'est pas publiée. Les conteneurs tournent sans compte root.
- **CI** : les workflows n'ont qu'un accès en lecture au dépôt (seule la publication des images écrit dans le
  registre) ; les actions tierces sont épinglées par commit.
