# ADR 0014 : Écarts de la maquette validée sur l'identité et la langue

- **Statut :** acceptée
- **Date :** 2026-12-04
- **Remplacement :** le point 1 (e-mail avec mot de passe) est remplacé par l'[ADR 0024](0024-validation-en-deux-etapes-totp-et-session-restreinte.md) : Identité n'a plus de mot de passe, la connexion se fait par code SMS, code e-mail ou Google.

## Contexte

La maquette validée précise plusieurs points que le cahier des charges ne prévoyait pas ou renvoyait à plus tard.

## Décision

1. **Connexion avec Google** proposée en premier (OpenID Connect, `spring-boot-starter-oauth2-client`), en plus du téléphone avec OTP par SMS et de l'e-mail avec mot de passe ; le numéro de téléphone reste vérifié par SMS pour tous les comptes.
2. **Validation en deux étapes (TOTP, RFC 6238)** facultative pour les commerçants, avec dix codes de secours hachés ; le secret TOTP est chiffré.
3. **Anglais dès la v1** : toutes les interfaces existent en français et en anglais (react-i18next pour le back-office et l'administration, next-intl pour la vitrine) ; la langue par défaut suit le pays de la boutique.

## Compromis accepté

Un fournisseur d'identité externe à intégrer et à tester ; plus de parcours de connexion à sécuriser ; tous les textes doivent passer par des clés de traduction dès le premier écran.

## Alternative écartée

Repousser ces fonctions à un lot ultérieur : la maquette validée les place dans le MVP.
