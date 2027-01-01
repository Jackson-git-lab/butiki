package ci.butiki.commerce.shop;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Ne voit que les réglages de la boutique courante : filtre Hibernate et Row-Level Security. */
interface ShopAdSettingsRepository extends JpaRepository<ShopAdSettings, UUID> {}
