package ci.butiki.commerce.orders;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

interface DeliveryZoneRepository extends JpaRepository<DeliveryZone, ZoneKey> {

    /** Zones de la boutique courante (filtre Hibernate), dans l'ordre de création. */
    List<DeliveryZone> findAllByOrderByCreatedAtAsc();
}
