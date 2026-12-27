package ci.butiki.commerce.orders;

import ci.butiki.commerce.tenancy.ShopContext;
import ci.butiki.commerce.tenancy.ShopDirectory;
import io.swagger.v3.oas.annotations.media.Schema;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.Arrays;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Pattern;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Désabonnement des offres par SMS, sans connexion et sans dépendre de la réception d'un « STOP » par l'opérateur :
 * le client ouvre un lien signé {@code {slug}.butiki.ci/stop/{jeton}}.
 *
 * <p>Le jeton est {@code base64url(customerId) + base64url(mac)}, où mac est un HMAC-SHA256 de la boutique et du client
 * réduit à 72 bits : 34 caractères, rien à enregistrer. La boutique vient de l'adresse du lien et entre dans le calcul,
 * le jeton d'une boutique ne vaut donc rien chez une autre. Il ne permet que de retirer l'accord.
 */
@Service
class SmsUnsubscribe {

    private static final String ALGORITHM = "HmacSHA256";
    private static final int MAC_BYTES = 9;
    private static final int ID_LENGTH = 22;
    /** 16 octets puis 9 en base64url sans bourrage : 22 et 12 caractères. */
    private static final Pattern WELL_FORMED = Pattern.compile("[A-Za-z0-9_-]{34}");

    /** L'état de l'accord, sans aucune donnée personnelle. */
    record SmsSubscription(
            String shopName,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            boolean subscribed) {}

    private final ShopCustomerRepository customers;
    private final ShopDirectory directory;
    private final TransactionTemplate transactions;
    private final Clock clock;
    private final SecretKeySpec key;

    SmsUnsubscribe(
            ShopCustomerRepository customers,
            ShopDirectory directory,
            PlatformTransactionManager transactionManager,
            Clock clock,
            @Value("${butiki.tracking.code-key:dev-seulement-a-remplacer}") String codeKey) {
        this.customers = customers;
        this.directory = directory;
        this.transactions = new TransactionTemplate(transactionManager);
        this.clock = clock;
        this.key = new SecretKeySpec(codeKey.getBytes(StandardCharsets.UTF_8), ALGORITHM);
    }

    String token(UUID shopId, UUID customerId) {
        var encoder = Base64.getUrlEncoder().withoutPadding();
        byte[] id = ByteBuffer.allocate(16)
                .putLong(customerId.getMostSignificantBits())
                .putLong(customerId.getLeastSignificantBits())
                .array();
        return encoder.encodeToString(id) + encoder.encodeToString(mac(shopId, customerId));
    }

    /** Jeton à proposer au client de la commande, s'il reçoit les offres ; la boutique courante doit être posée. */
    Optional<String> tokenFor(Order order) {
        UUID customerId = order.getShopCustomerId();
        if (customerId == null) {
            return Optional.empty();
        }
        return customers
                .findById(new ShopCustomerKey(order.getShopId(), customerId))
                .filter(ShopCustomer::isSmsMarketingConsent)
                .map(customer -> token(order.getShopId(), customerId));
    }

    /** Vide pour une boutique absente, un jeton inconnu ou falsifié : les cas sont indiscernables. */
    Optional<SmsSubscription> status(String slug, String token) {
        return onCustomer(slug, token, ShopCustomer::isSmsMarketingConsent);
    }

    /** Retire l'accord ; le redemander ne change rien. */
    Optional<SmsSubscription> unsubscribe(String slug, String token) {
        return onCustomer(slug, token, customer -> {
            customer.revokeConsents(true, false, clock.instant());
            customers.saveAndFlush(customer);
            return false;
        });
    }

    private Optional<SmsSubscription> onCustomer(String slug, String token, Function<ShopCustomer, Boolean> action) {
        Optional<UUID> shopId = directory.publishedShopId(slug);
        Optional<UUID> customerId = shopId.flatMap(shop -> verify(shop, token));
        if (customerId.isEmpty()) {
            return Optional.empty();
        }
        UUID shop = shopId.get();
        String shopName = directory.nameOf(shop).orElse(null);
        // La boutique est posée avant la transaction : c'est elle que PostgreSQL reçoit pour la Row-Level Security.
        return ShopContext.run(
                shop,
                () -> transactions.execute(status -> customers
                        .findById(new ShopCustomerKey(shop, customerId.get()))
                        .map(customer -> new SmsSubscription(shopName, action.apply(customer)))));
    }

    private Optional<UUID> verify(UUID shopId, String token) {
        if (token == null || !WELL_FORMED.matcher(token).matches()) {
            return Optional.empty();
        }
        var decoder = Base64.getUrlDecoder();
        ByteBuffer id = ByteBuffer.wrap(decoder.decode(token.substring(0, ID_LENGTH)));
        UUID customerId = new UUID(id.getLong(), id.getLong());
        byte[] given = decoder.decode(token.substring(ID_LENGTH));
        return MessageDigest.isEqual(given, mac(shopId, customerId)) ? Optional.of(customerId) : Optional.empty();
    }

    private byte[] mac(UUID shopId, UUID customerId) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(key);
            byte[] digest = mac.doFinal(("sms-stop:" + shopId + ":" + customerId).getBytes(StandardCharsets.UTF_8));
            return Arrays.copyOf(digest, MAC_BYTES);
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new IllegalStateException("HMAC-SHA256 indisponible", e);
        }
    }
}
