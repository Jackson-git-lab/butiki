package ci.butiki.commerce.shop;

import ci.butiki.commerce.shop.ShopRejectedException.Reason;
import ci.butiki.commerce.tenancy.Ids;
import ci.butiki.commerce.tenancy.ShopContext;
import ci.butiki.commerce.tenancy.ShopLifecycle;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Fermeture d'une boutique, réouverture par l'équipe et effacement après le délai. La boutique est verrouillée pendant
 * chaque changement ; une commande en cours d'écriture la retient ({@code ShopDirectory.holdOpen}).
 */
@Service
class ShopClosures {

    static final String CLOSED_EVENT = "commerce.shop.closed";
    static final String REOPENED_EVENT = "commerce.shop.reopened";
    static final String PURGE_ANNOUNCED_EVENT = "commerce.shop.purge-announced";

    private static final Logger LOG = LoggerFactory.getLogger(ShopClosures.class);

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final ShopRepository shops;
    private final ShopOutbox outbox;
    private final List<ShopLifecycle> modules;
    private final ApplicationEventPublisher events;
    private final ClosureProperties properties;
    private final Clock clock;
    private final CustomDomainStore domains;
    private final IdentityVerifications verifications;

    ShopClosures(
            JdbcTemplate jdbc,
            TransactionTemplate transactions,
            ShopRepository shops,
            ShopOutbox outbox,
            List<ShopLifecycle> modules,
            ApplicationEventPublisher events,
            ClosureProperties properties,
            Clock clock,
            CustomDomainStore domains,
            IdentityVerifications verifications) {
        this.verifications = verifications;
        this.domains = domains;
        this.jdbc = jdbc;
        this.transactions = transactions;
        this.shops = shops;
        this.outbox = outbox;
        this.modules = modules;
        this.events = events;
        this.properties = properties;
        this.clock = clock;
    }

    /** Ferme la boutique. Redemandée pour une boutique déjà fermée, rend le même résultat. */
    ClosureResponse close(UUID shopId, String name, UUID actor) {
        return inShop(shopId, shop -> {
            if (name == null || !name.strip().equals(shop.getName())) {
                throw new ShopRejectedException(Reason.NAME_MISMATCH);
            }
            if (shop.getStatus() == ShopStatus.CLOSED) {
                return view(shop);
            }
            if (modules.stream().anyMatch(module -> module.blocksClosure(shopId))) {
                throw new ShopRejectedException(Reason.ORDERS_IN_PROGRESS);
            }
            Instant at = now();
            shop.close(at);
            Shop saved = shops.saveAndFlush(shop);
            modules.forEach(module -> module.closed(shopId, actor.toString()));
            log(shopId, "CLOSED", null, actor, at);
            publishClosed(saved);
            events.publishEvent(new ShopChanged(shopId));
            return view(saved);
        });
    }

    /** La fermeture en cours, s'il y en a une. */
    Optional<ClosureResponse> find(UUID shopId) {
        return ShopContext.run(
                shopId,
                () -> transactions.execute(tx -> shops.findById(shopId)
                        .filter(shop -> shop.getStatus() == ShopStatus.CLOSED)
                        .map(this::view)));
    }

    /**
     * Réouverture par l'équipe, dans le délai. La boutique redevient un brouillon.
     *
     * @return vrai si le compte de paiement était déjà fermé : il n'est pas rétabli
     */
    boolean reopen(UUID shopId, String reason, UUID actor) {
        String cleaned = reason == null ? "" : reason.strip();
        if (cleaned.length() < 3 || cleaned.length() > 500) {
            throw new ShopRejectedException(Reason.INVALID_MODERATION_REASON);
        }
        return inShop(shopId, shop -> {
            Instant at = now();
            boolean inTime = shop.getClosedAt()
                    .map(closed -> at.isBefore(closed.plus(properties.closedShopRetention())))
                    .orElse(false);
            if (!inTime) {
                throw new ShopRejectedException(Reason.NOT_REOPENABLE);
            }
            boolean settled = shop.getPaymentsSettledAt().isPresent();
            shop.reopen();
            shops.saveAndFlush(shop);
            modules.forEach(module -> module.reopened(shopId, actor.toString()));
            log(shopId, "REOPENED", cleaned, actor, at);
            outbox.publish(shopId, REOPENED_EVENT, Map.of("reopenedAt", at.toString()), at);
            events.publishEvent(new ShopChanged(shopId));
            return settled;
        });
    }

    /** Paiements a confirmé : sans effet si la boutique a rouvert entre-temps. */
    void paymentsSettled(UUID shopId, Instant settledAt) {
        ShopContext.run(
                shopId,
                () -> transactions.executeWithoutResult(tx -> jdbc.update("""
                        update shop.shops set payments_settled_at = ?, version = version + 1
                        where id = ? and status = 'CLOSED' and payments_settled_at is null
                        """, Timestamp.from(settledAt), shopId)));
    }

    /** Les boutiques fermées pas encore effacées, toutes confondues. */
    List<UUID> pending() {
        return transactions.execute(tx -> {
            jdbc.queryForObject("select set_config('app.platform_read', 'on', true)", String.class);
            return jdbc.queryForList(
                    "select id from shop.shops where status = 'CLOSED' and purged_at is null order by closed_at",
                    UUID.class);
        });
    }

    /** Fait avancer une fermeture : rappel à Paiements, avis au propriétaire, puis effacement. Sûr à rejouer. */
    void advance(UUID shopId) {
        boolean due = inShop(shopId, shop -> {
            if (shop.getStatus() != ShopStatus.CLOSED || shop.getPurgedAt().isPresent()) {
                return false;
            }
            Instant at = now();
            Instant closedAt = shop.getClosedAt().orElseThrow();
            Instant purgeFrom = closedAt.plus(properties.closedShopRetention());
            boolean settled = shop.getPaymentsSettledAt().isPresent();
            if (!settled
                    && shop.getClosureAnnouncedAt()
                            .map(last -> !at.isBefore(last.plus(properties.announcementInterval())))
                            .orElse(true)) {
                shop.announceClosure(at);
                publishClosed(shop);
            }
            if (shop.getPurgeNotifiedAt().isEmpty() && !at.isBefore(purgeFrom.minus(properties.purgeNotice()))) {
                shop.markPurgeNotified(at);
                announcePurge(shop, at, purgeFrom);
            }
            shops.saveAndFlush(shop);
            boolean notified = shop.getPurgeNotifiedAt()
                    .map(sent -> !at.isBefore(sent.plus(properties.purgeNotice())))
                    .orElse(false);
            if (!at.isBefore(purgeFrom) && !settled) {
                LOG.warn("Boutique {} : effacement retenu, Paiements n'a pas confirmé la fermeture", shopId);
            }
            // Tant que de l'argent reste à rendre, le commerçant a besoin de l'identité de ses clients.
            return settled && notified && !at.isBefore(purgeFrom);
        });
        if (due) {
            purge(shopId);
        }
    }

    /**
     * Rejoue une fermeture, et son effacement s'il avait eu lieu, pour une boutique revenue avec la restauration d'une
     * sauvegarde. La date de fermeture d'origine est gardée. Sûr à rejouer.
     */
    ShopReplay.Result replay(UUID shopId, Instant closedAt, boolean purged) {
        boolean known = Boolean.TRUE.equals(
                ShopContext.run(shopId, () -> transactions.execute(tx -> shops.existsById(shopId))));
        if (!known) {
            return ShopReplay.Result.ABSENT;
        }
        boolean toPurge = inShop(shopId, shop -> {
            Instant at = now();
            if (shop.getStatus() != ShopStatus.CLOSED) {
                shop.close(closedAt);
                Shop saved = shops.saveAndFlush(shop);
                modules.forEach(module -> module.closed(shopId, "SYSTEM"));
                log(shopId, "CLOSED", null, null, at);
                publishClosed(saved);
                events.publishEvent(new ShopChanged(shopId));
            }
            if (!purged || shop.getPurgedAt().isPresent()) {
                return false;
            }
            // Le propriétaire a été prévenu la première fois : si l'effacement doit attendre, il n'attend pas l'avis.
            shop.markPurgeNotified(at.minus(properties.purgeNotice()));
            shops.saveAndFlush(shop);
            return true;
        });
        if (!toPurge) {
            return ShopReplay.Result.DONE;
        }
        purge(shopId);
        return inShop(shopId, shop -> shop.getPurgedAt().isPresent())
                ? ShopReplay.Result.DONE
                : ShopReplay.Result.PENDING;
    }

    private void purge(UUID shopId) {
        boolean done = ShopContext.run(
                shopId,
                () -> modules.stream().map(module -> module.purge(shopId)).toList().stream()
                        .allMatch(Boolean.TRUE::equals));
        if (!done) {
            LOG.warn("Boutique {} : effacement à reprendre", shopId);
            return;
        }
        inShop(shopId, shop -> {
            if (shop.getStatus() == ShopStatus.CLOSED && shop.getPurgedAt().isEmpty()) {
                Instant at = now();
                domains.deleteAll(shopId);
                verifications.erase(shopId);
                shop.purge(at);
                shops.saveAndFlush(shop);
                log(shopId, "PURGED", null, null, at);
                events.publishEvent(new ShopChanged(shopId));
            }
            return null;
        });
    }

    /** Dans une transaction de la boutique, sa ligne verrouillée. */
    private <T> T inShop(UUID shopId, Function<Shop, T> work) {
        return ShopContext.run(
                shopId,
                () -> transactions.execute(tx -> {
                    jdbc.queryForList("select id from shop.shops where id = ? for update", UUID.class, shopId);
                    Shop shop = shops.findById(shopId).orElseThrow(ShopSettings.ShopNotFoundException::new);
                    return work.apply(shop);
                }));
    }

    private void publishClosed(Shop shop) {
        outbox.publish(
                shop.getId(),
                CLOSED_EVENT,
                Map.of("closedAt", shop.getClosedAt().orElseThrow().toString()),
                now());
    }

    /** Le contact vient des informations légales : Notifications a effacé celui qu'il gardait. */
    private void announcePurge(Shop shop, Instant at, Instant purgeFrom) {
        shop.getLegal().filter(legal -> legal.phone() != null).ifPresent(legal -> {
            Map<String, Object> merchant = new LinkedHashMap<>();
            merchant.put("phone", legal.phone());
            if (legal.email() != null) {
                merchant.put("email", legal.email());
            }
            // Le préavis court à partir d'aujourd'hui, même si la tâche a pris du retard.
            Instant earliest = at.plus(properties.purgeNotice());
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("shopName", shop.getName());
            data.put("shopCountry", shop.getCountry().code());
            data.put("purgeAt", (earliest.isAfter(purgeFrom) ? earliest : purgeFrom).toString());
            data.put("merchant", merchant);
            outbox.publish(shop.getId(), PURGE_ANNOUNCED_EVENT, data, at);
        });
    }

    private ClosureResponse view(Shop shop) {
        Instant closedAt = shop.getClosedAt().orElseThrow();
        return new ClosureResponse(
                closedAt,
                closedAt.plus(properties.closedShopRetention()),
                shop.getPaymentsSettledAt().isPresent(),
                shop.getPurgedAt().isPresent());
    }

    private void log(UUID shopId, String action, String reason, UUID actor, Instant at) {
        jdbc.update("""
                insert into shop.closure_log (id, shop_id, action, reason, actor_account_id, created_at)
                values (?, ?, ?, ?, ?, ?)
                """, Ids.next(), shopId, action, reason, actor, Timestamp.from(at));
    }

    /** À la précision de la base : une date relue est la même. */
    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }
}
