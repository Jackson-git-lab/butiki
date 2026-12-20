# ADR 0024 : Validation en deux étapes par TOTP et session restreinte

- **Statut :** acceptée.
- **Date :** 2026-12-20

## Contexte

Identité n'a pas de mot de passe : on se connecte par code SMS, code e-mail ou Google. La validation par application d'authentification (TOTP) doit donc être le second facteur de ces trois parcours, sans changer leurs réponses ni les clients qui les appellent, et sans toucher aux comptes qui ne l'ont pas activée. Les autres services ne lisent que le jeton d'accès (JWT) : ils ne rappellent pas Identité.

## Décision

1. **Le premier facteur ouvre toujours une session**, mais si le compte a un TOTP actif (ligne confirmée de `totp_credentials`), ses jetons ne portent que le rôle `CUSTOMER`, sans boutique ni rôle de plateforme, tant que le second facteur n'a pas été saisi. Les services n'ont rien à changer : un jeton restreint n'a simplement pas les rôles.
2. **`POST /auth/2fa/verify`** (cookie de rafraîchissement, code de l'application ou code de secours) élève la session : mêmes contrôles que le renouvellement, dans l'ordre session, puis code, puis consommation du jeton de rafraîchissement. Un code faux ne fait donc pas tourner les jetons. Sur une session déjà complète, la même route sert de réauthentification : `auth_time` passe à maintenant.
3. **Claims** : `amr` (RFC 8176 : `sms`, `otp`, `mfa` ; locales : `email`, `google`, `recovery`), mémorisé dans `sessions.amr`. `auth_time` est la dernière authentification forte, lue dans `sessions.authenticated_at` (par défaut `created_at`) ; un renouvellement ne la change pas.
4. **La restriction est recalculée à chaque renouvellement** : une session sans `mfa` perd ses droits dès que le compte active la validation, au plus tard 15 minutes après (durée du jeton d'accès). La session qui active la validation est élevée du même coup. Désactiver la validation retire `otp`, `recovery` et `mfa` des sessions du compte, pour qu'une réactivation ne retrouve pas d'anciennes sessions déjà validées.
5. **Les réglages de sécurité sont fermés aux sessions restreintes** : `/me/phone` et `/auth/2fa/*` sauf `verify` répondent 403 `mfa.required`. Sans cela, un voleur d'un seul premier facteur pourrait changer le téléphone ou désactiver la validation.
6. **Les essais comptent dans le blocage progressif de l'activation** (mêmes compteurs : application et secours confondus) et un code TOTP ne sert qu'une fois (mise à jour conditionnelle du dernier pas utilisé). Chaque vérification, échec, réauthentification et usage d'un code de secours est écrit dans `security_events` dans la même transaction que le changement d'état, avec un compteur Micrometer.

## Conséquences

- Aucune migration : les colonnes `amr` et `authenticated_at` existaient déjà.
- Les jetons émis avant ce changement n'ont pas de claim `amr` : ils valent « sans second facteur » et sont restreints à leur renouvellement si le compte a un TOTP.
- Un code TOTP valide consommé par une vérification dont le renouvellement échoue ensuite (jeton échangé en parallèle) est perdu : la personne saisit le code suivant.
- Le contrôle de payments (« `auth_time` de moins de 10 minutes », 403 `auth.reauthentication-required`) n'a pas changé : il lit le même claim, que la réauthentification remet à jour.
