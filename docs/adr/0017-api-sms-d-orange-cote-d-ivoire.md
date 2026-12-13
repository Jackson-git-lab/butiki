# ADR 0017 : API SMS d'Orange Côte d'Ivoire pour les OTP et les alertes

- **Statut :** acceptée, portée précisée par l'[ADR 0018](0018-butiki-couvre-les-pays-ou-wave-fonctionne.md) (choix valable pour la Côte d'Ivoire). Les SMS entrent désormais dans le budget mensuel et sont moins nombreux par commande ([ADR 0022](0022-demarrer-sur-un-seul-serveur.md))
- **Date :** 2026-12-06

## Contexte

Les OTP de connexion et les alertes de commande partent par SMS. Il faut un nom d'expéditeur « Butiki » (11 caractères au plus, validé localement), une API simple et un coût par message faible, car les SMS ne sont pas couverts par le budget mensuel.

Prix relevés en décembre 2026 vers un mobile ivoirien : Twilio environ 0,49 $ (≈ 300 FCFA), Plivo 0,30 à 0,50 $ selon l'opérateur, agrégateurs locaux de 9 à 20 FCFA. L'API d'Orange Développeur pour la Côte d'Ivoire fonctionne par forfaits prépayés, avec un nom d'expéditeur gratuit après validation par l'équipe locale.

## Décision

Les SMS passent par l'**API SMS d'Orange Côte d'Ivoire** (OAuth 2.0 `client_credentials`, forfaits prépayés, 5 SMS par seconde). Le service Notifications l'utilise derrière une interface `FournisseurSms`, avec un circuit breaker et un repli par e-mail (Mailpit en développement). Les messages restent dans l'alphabet GSM 7 bits et 160 caractères.

## Compromis accepté

Débit limité à 5 SMS par seconde et forfaits à racheter : suffisant au lancement, à surveiller avec une alerte sur le solde. La validation du nom d'expéditeur prend quelques jours. Le prix exact du forfait est à confirmer sur la console avant l'achat.

## Alternative écartée

Twilio : API excellente mais environ quinze fois plus cher par SMS. Un agrégateur local reste possible à la place d'Orange grâce à l'interface.
