package ci.butiki.commerce.catalog;

import io.micrometer.core.instrument.MeterRegistry;
import java.time.Clock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Tâche d'expiration des réservations ; {@code butiki.stock.expiry.enabled=false} la coupe. */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnBooleanProperty(name = "butiki.stock.expiry.enabled", matchIfMissing = true)
class StockExpiryConfiguration {

    @Bean
    StockReservationExpiry stockReservationExpiry(
            JdbcTemplate jdbc,
            CatalogStockReservations reservations,
            PlatformTransactionManager transactionManager,
            Clock clock,
            MeterRegistry meters,
            StockProperties properties) {
        return new StockReservationExpiry(
                jdbc, reservations, new TransactionTemplate(transactionManager), clock, meters, properties);
    }
}
