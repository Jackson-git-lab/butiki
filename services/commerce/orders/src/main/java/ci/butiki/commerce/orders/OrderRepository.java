package ci.butiki.commerce.orders;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Lit et écrit les commandes de la boutique courante (filtre Hibernate et Row-Level Security). */
interface OrderRepository extends JpaRepository<Order, OrderKey> {

    Optional<Order> findByIdempotencyKey(UUID idempotencyKey);
}
