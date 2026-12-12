# ADR 0018 : Butiki couvre les pays où Wave fonctionne

- **Statut :** acceptée ; le point 5 (Wave) est précisé par l'[ADR 0021](0021-paiement-wave-par-jeko-butiki-fournisseur-de-services.md).
- **Date :** 2026-12-11

## Contexte

Butiki n'est pas réservé à la Côte d'Ivoire : il s'adresse aux commerçants de tous les pays où Wave fonctionne. La maquette validée le prévoit déjà (`packages/ui/src/lib/countries.ts`) : dix pays, chacun avec son indicatif, sa longueur de numéro, sa devise et la langue de ses vitrines.

| Pays               | Indicatif | Devise | Décimales (ISO 4217) | Langue de la vitrine | Fuseau |
| ------------------ | --------- | ------ | -------------------- | -------------------- | ------ |
| Côte d'Ivoire (CI) | +225      | XOF    | 0                    | fr                   | UTC    |
| Sénégal (SN)       | +221      | XOF    | 0                    | fr                   | UTC    |
| Mali (ML)          | +223      | XOF    | 0                    | fr                   | UTC    |
| Burkina Faso (BF)  | +226      | XOF    | 0                    | fr                   | UTC    |
| Niger (NE)         | +227      | XOF    | 0                    | fr                   | UTC+1  |
| Cameroun (CM)      | +237      | XAF    | 0                    | fr                   | UTC+1  |
| Guinée (GN)        | +224      | GNF    | 0                    | fr                   | UTC    |
| Gambie (GM)        | +220      | GMD    | 2                    | en                   | UTC    |
| Sierra Leone (SL)  | +232      | SLE    | 2                    | en                   | UTC    |
| Ouganda (UG)       | +256      | UGX    | 0                    | en                   | UTC+3  |

Le reste du dépôt suppose la Côte d'Ivoire : devise `XOF` écrite en dur, numéros `+225` et mobiles 01, 05, 07, SMS par Orange Côte d'Ivoire, mentions légales ivoiriennes.

## Décision

1. **Le pays est un attribut de la boutique**, choisi à l'inscription et fixé ensuite (en changer reviendrait à changer la devise de tous les prix et commandes ; cela passe par le support). Code ISO 3166-1 alpha-2. Un commerçant peut avoir des boutiques dans plusieurs pays.
2. **Le pays fixe le reste** : devise, indicatif et règles de téléphone, langue par défaut de la vitrine (ADR 0014), fuseau d'affichage, moyens de paiement et fournisseur de SMS disponibles. Un seul référentiel de pays (`contracts/countries.json`) donne les valeurs communes au front et au back.
3. **Montants en unités mineures de la devise** (exposant ISO 4217), toujours en `bigint` avec la devise à côté. Pour XOF, XAF, GNF et UGX, l'unité mineure est l'unité : rien ne change pour les données existantes. Pour GMD et SLE, 1 dalasi = 100 bututs, 1 leone = 100 cents. La conversion n'a lieu qu'aux bords : affichage, saisie, appels aux prestataires.
4. **Téléphones validés par pays avec libphonenumber** côté Java (Identité, Commerce) : format E.164 et, pour les clients, numéro mobile. Le front garde la table légère de `countries.ts` (longueur, regroupement) comme premier contrôle ; le serveur décide. Un numéro national est interprété avec le pays de la boutique, plus jamais avec +225 par défaut.
5. **Wave par pays** : le commerçant connecte le compte Wave Business de son pays (ADR 0013) ; la session est créée dans la devise de la boutique. **Paiement par carte seulement là où le prestataire ouvre des comptes marchands** (Paystack : la Côte d'Ivoire parmi nos pays) ; ailleurs, l'option n'est pas proposée. Le paiement à la livraison reste partout.
6. **SMS par pays derrière la même interface** : une table indicatif → fournisseur (Orange Côte d'Ivoire au lancement, ADR 0017). Sans fournisseur pour un pays, l'OTP passe par e-mail ou Google et les alertes par e-mail.
7. **Mentions légales génériques** : le vendeur s'identifie (nom, adresse, e-mail, téléphone, numéro d'immatriculation s'il en a un) et ses conditions de vente relèvent du droit de son pays. Les références de loi sont des données par pays, relues par un juriste avant l'ouverture du pays ; la Côte d'Ivoire est rédigée la première.
8. **Hébergement inchangé** (ADR 0010) : mêmes serveurs et même domaine pour tous les pays ; le CDN absorbe la lecture des vitrines.

## Compromis accepté

Un pays de plus demande de vérifier Wave, la carte, les SMS et le texte légal, avant de l'ouvrir à l'inscription : la liste des pays proposés peut être plus courte que le référentiel. libphonenumber ajoute une dépendance (quelques Mo) et ses métadonnées doivent être mises à jour avec la bibliothèque. Les vitrines d'Ouganda sont plus loin de nos serveurs, la latence des pages non cachées y sera plus élevée. Le budget reste suivi en FCFA.

## Alternative écartée

Un déploiement par pays : isolation juridique plus nette, mais dix fois l'exploitation, hors budget. Le pays porté par le compte du commerçant : un commerçant pourrait vendre dans deux pays, et c'est la boutique que voit l'acheteur. Une table de préfixes mobiles écrite à la main en Java : légère, mais à maintenir à chaque changement de plan de numérotation (la Côte d'Ivoire est passée à dix chiffres en 2021).
