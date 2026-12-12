# ADR 0020 : Les envois de notifications sont suivis en base

- **Statut :** acceptée
- **Date :** 2026-12-12

## Contexte

Le worker de notifications reçoit des événements « au moins une fois » et envoie SMS et e-mails à des fournisseurs lents, limités à 5 SMS par seconde et parfois en panne. Un envoi ne doit ni bloquer la consommation, ni être perdu, ni se répéter sans raison.

## Décision

1. **Deux étages.** Le consommateur RabbitMQ n'écrit qu'en base, dans une transaction : marque de dédoublonnage (`processed_events`), effets (contact de la commande, lignes `outgoing_messages` en attente), puis accusé de réception. Un répartiteur planifié réserve un lot (`FOR UPDATE SKIP LOCKED`, bail de 2 min), envoie hors transaction et note le résultat.
2. **Les nouvelles tentatives sont dans la base**, pas dans RabbitMQ : `next_attempt_at` porte le délai (30 s, 2 min, 10 min, 30 min, ±20 %), visible et interrogeable. RabbitMQ ne sert qu'aux erreurs de consommation (3 essais, puis file morte).
3. **Repli** : après un échec définitif ou 5 essais, la même ligne repart par e-mail si une adresse existe, sinon elle passe à `FAILED`. Un message non envoyé après 24 h n'est plus envoyé.
4. **Données personnelles** : numéro et adresse restent en clair tant que le message attend, puis sont effacés ; on garde une empreinte HMAC et un repère masqué. Le texte rendu n'est jamais stocké.

## Compromis accepté

Un plantage pendant le bail peut provoquer un double envoi. La limite de débit est propre à chaque instance. Le répartiteur interroge la base toutes les 2 s, ce qui ajoute un délai moyen d'une seconde au premier envoi.

## Alternative écartée

Files de reprise dans RabbitMQ (TTL ou plugin de messages différés) : plus difficiles à observer, à corriger et à purger des données personnelles.
