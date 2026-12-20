package ci.butiki.commerce.orders;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Adresses des clients de la boutique courante (filtre Hibernate et Row-Level Security). */
interface CustomerAddressRepository extends JpaRepository<CustomerAddress, CustomerAddressKey> {

    List<CustomerAddress> findByShopCustomerIdOrderByLastUsedAtDesc(UUID shopCustomerId);
}
