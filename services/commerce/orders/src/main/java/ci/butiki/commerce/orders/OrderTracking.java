package ci.butiki.commerce.orders;

import ci.butiki.commerce.tenancy.ShopContext;
import ci.butiki.commerce.tenancy.ShopDirectory;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Suivi d'une commande par un lien que le client garde. Le lien contient un jeton tiré au hasard (256 bits, base64url) :
 * impossible à deviner. La base n'en garde que l'empreinte SHA-256 ({@code orders.order_tracking}) ; le jeton en clair
 * n'existe que dans la réponse à la création de la commande.
 *
 * <p>Les messages envoyés au client portent un second lien, plus court ({@link TrackingCodes}), dont la base ne garde
 * aussi que l'empreinte.
 *
 * <p>La lecture est publique et ne renvoie jamais de donnée personnelle (voir {@link TrackingView}). La commande est
 * retrouvée par l'empreinte, hors Row-Level Security, puis lue sous sa boutique comme toute autre commande.
 */
@Service
public class OrderTracking {

    private static final int TOKEN_BYTES = 32;
    /** 32 octets en base64url sans bourrage : 43 caractères. */
    private static final Pattern WELL_FORMED = Pattern.compile("[A-Za-z0-9_-]{43}");

    private static final SecureRandom RANDOM = new SecureRandom();

    /** Où est la commande, sans rien de plus. */
    record Located(UUID shopId, UUID orderId) {}

    @PersistenceContext
    private EntityManager entities;

    private final Orders orders;
    private final ShopDirectory directory;
    private final TransactionTemplate readOnly;
    private final TrackingCodes codes;
    private final SmsUnsubscribe smsUnsubscribe;

    OrderTracking(
            Orders orders,
            ShopDirectory directory,
            SmsUnsubscribe smsUnsubscribe,
            PlatformTransactionManager transactionManager,
            @Value("${butiki.tracking.code-key:dev-seulement-a-remplacer}") String codeKey) {
        this.codes = new TrackingCodes(codeKey);
        this.orders = orders;
        this.directory = directory;
        this.smsUnsubscribe = smsUnsubscribe;
        this.readOnly = new TransactionTemplate(transactionManager);
        this.readOnly.setReadOnly(true);
    }

    /** Un nouveau jeton, 256 bits d'entropie venant de {@link SecureRandom}. */
    static String newToken() {
        byte[] bytes = new byte[TOKEN_BYTES];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /** Un jeton qui n'a pas la forme d'un des nôtres est refusé avant tout accès à la base. */
    static boolean wellFormed(String token) {
        return token != null && WELL_FORMED.matcher(token).matches();
    }

    static String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * Crée le jeton de la commande et renvoie sa valeur en clair, à donner au client une seule fois. À appeler dans
     * la transaction qui crée la commande, une fois celle-ci écrite.
     */
    String issue(UUID shopId, UUID orderId) {
        String token = newToken();
        entities.createNativeQuery("""
                        INSERT INTO orders.order_tracking (token_hash, code_hash, shop_id, order_id)
                        VALUES (:hash, :codeHash, :shopId, :orderId)
                        """)
                .setParameter("hash", hash(token))
                .setParameter("codeHash", hash(codes.code(shopId, orderId)))
                .setParameter("shopId", shopId)
                .setParameter("orderId", orderId)
                .executeUpdate();
        return token;
    }

    /**
     * Ce que le jeton, ou le code court, donne à voir ; vide s'il est inconnu ou malformé (les deux cas sont
     * indiscernables).
     */
    public Optional<TrackingView> find(String token) {
        if (wellFormed(token)) {
            return locate("""
                    SELECT shop_id, order_id FROM orders.order_tracking WHERE token_hash = :hash
                    """, hash(token)).flatMap(this::read);
        }
        if (TrackingCodes.wellFormed(token)) {
            return locate("""
                    SELECT shop_id, order_id FROM orders.order_tracking WHERE code_hash = :hash
                    """, hash(token)).flatMap(this::read);
        }
        return Optional.empty();
    }

    private Optional<Located> locate(String query, String hash) {
        List<?> rows =
                entities.createNativeQuery(query).setParameter("hash", hash).getResultList();
        if (rows.isEmpty()) {
            return Optional.empty();
        }
        Object[] row = (Object[]) rows.get(0);
        return Optional.of(new Located((UUID) row[0], (UUID) row[1]));
    }

    /** La boutique est posée avant la transaction : c'est elle que PostgreSQL reçoit pour la Row-Level Security. */
    private Optional<TrackingView> read(Located located) {
        return ShopContext.run(located.shopId(), () -> {
            String shop = directory.nameOf(located.shopId()).orElse(null);
            String slug = directory.slugOf(located.shopId()).orElse(null);
            return Optional.ofNullable(readOnly.execute(status -> {
                Order order = orders.get(located.orderId());
                return TrackingView.of(order, shop, slug)
                        .withSmsStopToken(smsUnsubscribe.tokenFor(order).orElse(null));
            }));
        });
    }
}
