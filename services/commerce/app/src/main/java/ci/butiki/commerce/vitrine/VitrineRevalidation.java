package ci.butiki.commerce.vitrine;

import ci.butiki.commerce.catalog.ProductChanged;
import ci.butiki.commerce.shop.ShopChanged;
import ci.butiki.commerce.tenancy.ShopDirectory;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.client.RestClient;

/**
 * Régénération à la demande des pages de la vitrine : après le commit d'un changement (produit, apparence,
 * publication), Commerce prévient la vitrine, qui reconstruit les pages de cette boutique au prochain passage.
 *
 * <p>Appel en arrière-plan, sans réessai : si la vitrine ne répond pas, ses pages se régénèrent de toute façon
 * au bout de 60 secondes.
 */
@Component
@EnableConfigurationProperties(VitrineProperties.class)
class VitrineRevalidation {

    private static final Logger log = LoggerFactory.getLogger(VitrineRevalidation.class);

    private final VitrineProperties properties;
    private final ShopDirectory directory;
    private final RestClient http;
    private final Executor executor;

    @Autowired
    VitrineRevalidation(VitrineProperties properties, ShopDirectory directory, RestClient.Builder builder) {
        this(properties, directory, builder.requestFactory(withTimeout()), Executors.newVirtualThreadPerTaskExecutor());
    }

    private static JdkClientHttpRequestFactory withTimeout() {
        var requests = new JdkClientHttpRequestFactory();
        requests.setReadTimeout(Duration.ofSeconds(3));
        return requests;
    }

    VitrineRevalidation(
            VitrineProperties properties, ShopDirectory directory, RestClient.Builder builder, Executor executor) {
        this.properties = properties;
        this.directory = directory;
        this.http = builder.build();
        this.executor = executor;
    }

    @TransactionalEventListener(fallbackExecution = true)
    void on(ShopChanged event) {
        revalidate(event.shopId());
    }

    @TransactionalEventListener(fallbackExecution = true)
    void on(ProductChanged event) {
        revalidate(event.shopId());
    }

    private void revalidate(UUID shopId) {
        if (properties.url() == null || properties.url().toString().isBlank()) {
            return;
        }
        directory
                .slugOf(shopId)
                .ifPresent(slug -> executor.execute(() -> {
                    try {
                        http.post()
                                .uri(properties.url().resolve("/api/revalidate"))
                                .header("X-Revalidate-Token", properties.revalidateToken())
                                .contentType(MediaType.APPLICATION_JSON)
                                .body(Map.of("slug", slug))
                                .retrieve()
                                .toBodilessEntity();
                    } catch (RuntimeException e) {
                        log.warn("Vitrine non prévenue pour {} : {}", slug, e.getMessage());
                    }
                }));
    }
}
