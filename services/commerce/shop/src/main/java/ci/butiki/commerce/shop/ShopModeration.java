package ci.butiki.commerce.shop;

import ci.butiki.commerce.shop.AdminShopViews.ModerationEntry;
import ci.butiki.commerce.shop.AdminShopViews.ShopDetail;
import ci.butiki.commerce.shop.AdminShopViews.ShopPage;
import ci.butiki.commerce.shop.AdminShopViews.ShopSummary;
import ci.butiki.commerce.tenancy.Ids;
import ci.butiki.commerce.tenancy.ShopContext;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

/**
 * Modération des boutiques par l'équipe de la plateforme. La liste lit toutes les boutiques, en lecture seule, par la
 * politique {@code app.platform_read} ; le détail et les décisions se font dans le contexte de la boutique concernée,
 * sous la même Row-Level Security que le reste.
 */
@Service
class ShopModeration {

    static final String EVENT = "commerce.shop.moderated";
    private static final String CORRELATION_FIELD = "X-Correlation-Id";

    /** Filtres de la liste ; chacun est facultatif. */
    record Filters(String query, ModerationStatus moderation, ShopStatus status, String country) {}

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final ShopRepository shops;
    private final ApplicationEventPublisher events;
    private final Clock clock;
    private final JsonMapper json = JsonMapper.builder().build();

    ShopModeration(
            JdbcTemplate jdbc,
            TransactionTemplate transactions,
            ShopRepository shops,
            ApplicationEventPublisher events,
            Clock clock) {
        this.jdbc = jdbc;
        this.transactions = transactions;
        this.shops = shops;
        this.events = events;
        this.clock = clock;
    }

    ShopPage list(Filters filters, int limit, int offset) {
        List<Object> args = new ArrayList<>();
        StringBuilder where = new StringBuilder(" where true");
        if (filters.moderation() != null) {
            where.append(" and moderation_status = ?");
            args.add(filters.moderation().name());
        }
        if (filters.status() != null) {
            where.append(" and status = ?");
            args.add(filters.status().name());
        }
        if (filters.country() != null) {
            where.append(" and country = ?");
            args.add(filters.country());
        }
        if (filters.query() != null && !filters.query().isBlank()) {
            where.append(" and (slug ilike ? escape '\\' or name ilike ? escape '\\')");
            String pattern = "%" + escapeLike(filters.query().strip()) + "%";
            args.add(pattern);
            args.add(pattern);
        }
        return transactions.execute(tx -> {
            jdbc.queryForObject("select set_config('app.platform_read', 'on', true)", String.class);
            Long total = jdbc.queryForObject("select count(*) from shop.shops" + where, Long.class, args.toArray());
            List<Object> pageArgs = new ArrayList<>(args);
            pageArgs.add(limit);
            pageArgs.add(offset);
            List<ShopSummary> items = jdbc.query(
                    """
                    select id, slug, name, country, status, paused_at, moderation_status, moderated_at, created_at
                    from shop.shops""" + where + " order by created_at desc, id limit ? offset ?",
                    (rs, row) -> summary(rs),
                    pageArgs.toArray());
            return new ShopPage(items, total == null ? 0 : total, limit, offset);
        });
    }

    Optional<ShopDetail> detail(UUID shopId) {
        return ShopContext.run(
                shopId,
                () -> transactions.execute(tx -> shops.findById(shopId).map(shop -> detailOf(shop, history(shopId)))));
    }

    /**
     * Applique la décision, l'écrit au journal et dans l'outbox, dans une seule transaction. Une modification
     * concurrente de la boutique est refusée comme une action impossible : l'administrateur relit puis recommence.
     */
    ShopDetail moderate(UUID shopId, ModerationAction action, String reason, UUID actor) {
        try {
            return ShopContext.run(
                    shopId,
                    () -> transactions.execute(tx -> {
                        Shop shop = shops.findById(shopId).orElseThrow(ShopSettings.ShopNotFoundException::new);
                        ModerationStatus previous = shop.getModerationStatus();
                        Instant at = clock.instant();
                        shop.moderate(action, reason, actor, at);
                        Shop saved = shops.saveAndFlush(shop);
                        jdbc.update(
                                """
                        insert into shop.moderation_log
                            (id, shop_id, action, previous_status, new_status, reason, actor_account_id, created_at)
                        values (?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                                Ids.next(),
                                shopId,
                                action.name(),
                                previous.name(),
                                saved.getModerationStatus().name(),
                                saved.getModerationReason().orElseThrow(),
                                actor,
                                Timestamp.from(at));
                        publish(saved, action, previous, at, actor);
                        events.publishEvent(new ShopChanged(shopId));
                        return detailOf(saved, history(shopId));
                    }));
        } catch (OptimisticLockingFailureException e) {
            throw new ShopRejectedException(ShopRejectedException.Reason.MODERATION_NOT_ALLOWED);
        }
    }

    /** Aucune donnée personnelle : ni motif, ni nom, ni contact ; l'auteur est un identifiant interne. */
    private void publish(Shop shop, ModerationAction action, ModerationStatus previous, Instant at, UUID actor) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("action", action.name());
        data.put("moderationStatus", shop.getModerationStatus().name());
        data.put("previousStatus", previous.name());
        data.put("shopSlug", shop.getSlug());
        data.put("shopCountry", shop.getCountry().code());
        data.put("moderatedBy", actor.toString());
        data.put("moderatedAt", at.toString());
        jdbc.update(
                """
                insert into shop.outbox_events (shop_id, id, type, version, payload, correlation_id, occurred_at)
                values (?, ?, ?, 1, ?::jsonb, ?, ?)
                """,
                shop.getId(),
                Ids.next(),
                EVENT,
                json.writeValueAsString(data),
                MDC.get(CORRELATION_FIELD),
                Timestamp.from(at));
    }

    private List<ModerationEntry> history(UUID shopId) {
        return jdbc.query(
                """
                select id, action, previous_status, new_status, reason, actor_account_id, created_at
                from shop.moderation_log where shop_id = ? order by created_at desc, id desc
                """,
                (rs, row) -> new ModerationEntry(
                        rs.getObject("id", UUID.class),
                        ModerationAction.valueOf(rs.getString("action")),
                        ModerationStatus.valueOf(rs.getString("previous_status")),
                        ModerationStatus.valueOf(rs.getString("new_status")),
                        rs.getString("reason"),
                        rs.getObject("actor_account_id", UUID.class),
                        rs.getTimestamp("created_at").toInstant()),
                shopId);
    }

    private static ShopDetail detailOf(Shop shop, List<ModerationEntry> history) {
        ShopSummary summary = new ShopSummary(
                shop.getId(),
                shop.getSlug(),
                shop.getName(),
                shop.getCountry().code(),
                shop.getStatus(),
                shop.isPaused(),
                shop.getModerationStatus(),
                shop.getModeratedAt().orElse(null),
                shop.getCreatedAt());
        return new ShopDetail(
                summary,
                shop.getCategory(),
                shop.getTemplate(),
                shop.getOwnerAccountId(),
                shop.getPublishedAt().orElse(null),
                shop.getModerationReason().orElse(null),
                history);
    }

    private static ShopSummary summary(ResultSet rs) throws SQLException {
        Timestamp moderatedAt = rs.getTimestamp("moderated_at");
        return new ShopSummary(
                rs.getObject("id", UUID.class),
                rs.getString("slug"),
                rs.getString("name"),
                rs.getString("country").strip(),
                ShopStatus.valueOf(rs.getString("status")),
                rs.getTimestamp("paused_at") != null,
                ModerationStatus.valueOf(rs.getString("moderation_status")),
                moderatedAt == null ? null : moderatedAt.toInstant(),
                rs.getTimestamp("created_at").toInstant());
    }

    static String escapeLike(String text) {
        return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
