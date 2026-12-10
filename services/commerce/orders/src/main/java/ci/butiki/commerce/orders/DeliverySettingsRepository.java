package ci.butiki.commerce.orders;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface DeliverySettingsRepository extends JpaRepository<DeliverySettings, UUID> {}
