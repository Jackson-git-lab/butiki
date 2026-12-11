# ADR 0019 : Réservation du stock dans la transaction de la commande

- **Statut :** acceptée
- **Date :** 2026-12-11

## Contexte

La documentation prévoyait une réservation asynchrone : la commande est créée, `commerce.order.created` part, le catalogue réserve le stock puis publie `commerce.stock.reserved` ou `commerce.stock.insufficient`. Entre la vérification du stock et la réservation, deux acheteurs du dernier article reçoivent tous deux une commande acceptée ; l'un des deux est annulé après coup. Pour le paiement à la livraison, qui est le seul mode ouvert aujourd'hui, il n'y a pas de paiement à attendre : refuser tout de suite est plus simple pour l'acheteur et pour le commerçant. Les modules catalogue et commandes partagent la même application et la même base (ADR 0003).

## Décision

1. **La réservation se fait dans la transaction de la commande**, par un appel direct du module commandes à l'interface publique `StockReservations` du catalogue, juste après l'écriture de la commande. Si une ligne manque, toute la transaction est annulée (commande, numéro, réservations) et le client reçoit 409 `order.cart-changed` avec son panier à jour.
2. **`stockQuantity` est le stock disponible** : il baisse à la réservation. La décrémentation est une instruction SQL conditionnelle (`stock_quantity >= quantité`) protégée par la colonne `version` du produit, la même que celle de la modification par le commerçant : une modification faite sur une version périmée est refusée (409). Les produits sont pris dans un ordre fixe, pour éviter les interblocages. Une réservation qui perd la course relit et réessaie tout de suite ; après 5 conflits, 503 `order.stock-busy` avec `Retry-After: 1`.
3. **Chaque commande a une réservation** (`catalog.stock_reservations` et ses lignes), `ACTIVE` puis `CONSUMED` (remise au client), `RELEASED` (annulation) ou `EXPIRED`. L'annulation rend le stock dans sa propre transaction, une seule fois.
4. **Paiement en ligne : la réservation expire** (`butiki.stock.reservation-ttl`, 15 min) et `commerce.stock.reserved` est publié pour Paiements. Une tâche planifiée (toutes les instances, `FOR UPDATE SKIP LOCKED`) rend le stock des réservations échues et annule la commande encore impayée (`PAYMENT_EXPIRED`). Paiement à la livraison : ni expiration, ni événement.
5. **Le reste de l'ADR 0008 ne change pas** : la saga du paiement en ligne (session, webhook, compensation) reste asynchrone. Le catalogue ne consomme plus `commerce.order.created` ; `commerce.stock.insufficient` n'est pas émis tant que la réservation est synchrone.

## Compromis accepté

Le module commandes dépend du catalogue pour écrire, pas seulement pour lire ; les deux modules devront être séparés avec une API s'ils deviennent des services distincts. Un article très demandé (vente flash) fait attendre les commandes les unes derrière les autres et peut renvoyer des 503. Le stock saisi par le commerçant écrase le stock disponible, réservations en cours comprises. Les vitrines en cache n'affichent pas « épuisé » à chaque réservation.

## Alternative écartée

La réservation asynchrone par événement : elle accepte des commandes qu'il faudra annuler, et demande un second parcours (annulation après coup) pour un cas que la base règle en une instruction.
