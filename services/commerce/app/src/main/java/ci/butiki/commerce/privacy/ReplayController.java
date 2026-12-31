package ci.butiki.commerce.privacy;

import ci.butiki.commerce.orders.CustomerErasureReplay;
import ci.butiki.commerce.shop.ShopReplay;
import io.swagger.v3.oas.annotations.Hidden;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/**
 * Rejeu des effacements de clients et des fermetures de boutiques après la restauration d'une sauvegarde
 * (docs/exploitation/effacements.md). N'existe que pendant le rejeu ({@code butiki.privacy.replay-enabled}), exige le
 * secret entre services, et la passerelle ne route pas {@code /internal/**}.
 */
@RestController
@Hidden
@ConditionalOnBooleanProperty("butiki.privacy.replay-enabled")
class ReplayController {

    record Customer(UUID shopId, UUID customerId) {}

    record Customers(List<Customer> customers) {}

    record ClosedShop(UUID shopId, Instant closedAt, boolean purged) {}

    record ClosedShops(List<ClosedShop> shops) {}

    /** @param pending à reprendre, échecs compris */
    record Outcome(int done, int pending, int absent) {}

    private static final Logger LOG = LoggerFactory.getLogger(ReplayController.class);

    private final CustomerErasureReplay customers;
    private final ShopReplay shops;
    private final byte[] internalToken;

    ReplayController(
            CustomerErasureReplay customers,
            ShopReplay shops,
            @Value("${butiki.shop.internal-token}") String internalToken) {
        this.customers = customers;
        this.shops = shops;
        this.internalToken = internalToken.getBytes(StandardCharsets.UTF_8);
    }

    @PostMapping("/internal/privacy/replay/customers")
    ResponseEntity<Outcome> customers(
            @RequestBody Customers body, @RequestHeader(name = "X-Internal-Token", required = false) String token) {
        return run(
                token,
                body.customers(),
                customer -> customers
                        .replay(customer.shopId(), customer.customerId())
                        .name());
    }

    @PostMapping("/internal/privacy/replay/shops")
    ResponseEntity<Outcome> shops(
            @RequestBody ClosedShops body, @RequestHeader(name = "X-Internal-Token", required = false) String token) {
        return run(
                token,
                body.shops(),
                shop -> shops.replay(shop.shopId(), shop.closedAt(), shop.purged())
                        .name());
    }

    private <T> ResponseEntity<Outcome> run(String token, List<T> items, Function<T, String> replay) {
        // Comparaison en temps constant : la durée de la réponse ne dit rien du secret.
        if (token == null || !MessageDigest.isEqual(internalToken, token.getBytes(StandardCharsets.UTF_8))) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        int done = 0;
        int pending = 0;
        int absent = 0;
        for (T item : items) {
            try {
                switch (replay.apply(item)) {
                    case "DONE" -> done++;
                    case "ABSENT" -> absent++;
                    default -> pending++;
                }
            } catch (RuntimeException e) {
                // Un échec ne retient pas les autres ; il est compté et le rejeu peut être relancé.
                LOG.warn("Rejeu de {} en échec ({})", item, e.getClass().getSimpleName());
                pending++;
            }
        }
        return ResponseEntity.ok(new Outcome(done, pending, absent));
    }
}
