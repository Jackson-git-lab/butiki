package ci.butiki.commerce.tenancy;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Boutique courante du fil d'exécution : celle dont on lit et écrit les données.
 *
 * <p>Elle est posée par {@link ShopRequestInterceptor} pour les routes {@code /shops/{shopId}/…}, ou par le code
 * avec {@link #run(UUID, Supplier)}. Le filtre Hibernate et la Row-Level Security de PostgreSQL s'appuient tous
 * deux sur elle : sans boutique courante, aucune ligne d'une table de boutique n'est lisible.
 *
 * <p>Elle se choisit <b>avant</b> d'ouvrir la transaction : c'est au début de la transaction que
 * {@link ShopTransactionManager} la transmet à PostgreSQL.
 */
public final class ShopContext {

    private static final ThreadLocal<UUID> CURRENT = new ThreadLocal<>();

    private ShopContext() {}

    public static Optional<UUID> current() {
        return Optional.ofNullable(CURRENT.get());
    }

    /** La boutique courante, ou une erreur : ne jamais lire une table de boutique sans savoir laquelle. */
    public static UUID require() {
        UUID shopId = CURRENT.get();
        if (shopId == null) {
            throw new NoShopSelectedException();
        }
        return shopId;
    }

    /** Exécute {@code work} pour la boutique {@code shopId}, puis rétablit la boutique d'avant. */
    public static <T> T run(UUID shopId, Supplier<T> work) {
        Objects.requireNonNull(shopId, "shopId");
        UUID previous = CURRENT.get();
        if (!shopId.equals(previous) && TransactionSynchronizationManager.isActualTransactionActive()) {
            // PostgreSQL garderait la boutique du début de la transaction : la base et Hibernate divergeraient.
            throw new IllegalStateException("Changer de boutique au milieu d'une transaction est interdit");
        }
        CURRENT.set(shopId);
        try {
            return work.get();
        } finally {
            restore(previous);
        }
    }

    public static void run(UUID shopId, Runnable work) {
        run(shopId, () -> {
            work.run();
            return null;
        });
    }

    static void set(UUID shopId) {
        CURRENT.set(shopId);
    }

    static void clear() {
        CURRENT.remove();
    }

    private static void restore(UUID previous) {
        if (previous == null) {
            CURRENT.remove();
        } else {
            CURRENT.set(previous);
        }
    }
}
