package ci.butiki.commerce.shop;

import ci.butiki.commerce.shop.ShopRejectedException.Reason;
import ci.butiki.commerce.shop.VerificationViews.VerificationEntry;
import ci.butiki.commerce.shop.VerificationViews.VerificationPage;
import ci.butiki.commerce.shop.VerificationViews.VerificationResponse;
import ci.butiki.commerce.tenancy.Ids;
import ci.butiki.commerce.tenancy.ShopContext;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Vérification du vendeur : Jèko la fait, Paiements publie le statut du compte, la boutique en déduit le badge. Le
 * badge couvre le nom affiché au moment de la vérification ; un autre nom, ou un nom saisi seulement après, n'en a pas
 * tant que l'équipe ne l'a pas confirmé.
 */
@Service
class IdentityVerifications {

    static final String SELECT = """
            select status, seller_name_hash, verified_at, withdrawn_at, changed_at
            from shop.identity_verifications where shop_id = ?
            """;

    static final String LIST = """
            select s.id, s.slug, s.name, s.country, s.legal->>'sellerName' as seller_name,
                   v.status, v.seller_name_hash, v.verified_at, v.withdrawn_at, v.changed_at
            from shop.identity_verifications v
            join shop.shops s on s.id = v.shop_id
            order by v.changed_at desc, s.id
            """;

    /** Ligne de {@code shop.identity_verifications}. */
    record Verification(
            IdentityStatus status, String sellerNameHash, Instant verifiedAt, Instant withdrawnAt, Instant changedAt) {

        VerificationState state(String sellerName) {
            if (withdrawnAt != null) {
                return VerificationState.WITHDRAWN;
            }
            return switch (status) {
                case NONE -> VerificationState.NOT_VERIFIED;
                case PENDING -> VerificationState.PENDING;
                case SUSPENDED -> VerificationState.SUSPENDED;
                case READY ->
                    covers(sellerName) || (sellerNameHash == null && sellerName == null)
                            ? VerificationState.VERIFIED
                            : VerificationState.NAME_TO_REVIEW;
            };
        }

        /** Sans nom affiché, il n'y a rien à certifier. */
        boolean badge(String sellerName) {
            return state(sellerName) == VerificationState.VERIFIED && covers(sellerName);
        }

        private boolean covers(String sellerName) {
            return sellerName != null && hash(sellerName).equals(sellerNameHash);
        }
    }

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final ShopRepository shops;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    IdentityVerifications(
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

    /** Applique le statut publié par Paiements. Rejouable : un message plus ancien que le dernier reçu est ignoré. */
    void apply(UUID shopId, IdentityStatus status, Instant occurredAt) {
        ShopContext.run(
                shopId,
                () -> transactions.execute(tx -> {
                    Shop shop = lock(shopId).orElse(null);
                    // Boutique inconnue ou déjà effacée : aucune trace du vendeur à recréer.
                    if (shop == null || shop.getPurgedAt().isPresent()) {
                        return null;
                    }
                    Verification current = find(shopId).orElse(null);
                    if (current != null && !occurredAt.isAfter(current.changedAt())) {
                        return null;
                    }
                    String hash = current == null ? null : current.sellerNameHash();
                    Instant verifiedAt = current == null ? null : current.verifiedAt();
                    if (status == IdentityStatus.NONE) {
                        // Compte fermé : une nouvelle inscription sera vérifiée à nouveau.
                        hash = null;
                        verifiedAt = null;
                    } else if (status == IdentityStatus.READY && verifiedAt == null) {
                        verifiedAt = occurredAt;
                        hash = sellerName(shop).map(IdentityVerifications::hash).orElse(null);
                    }
                    jdbc.update("""
                            insert into shop.identity_verifications
                                (shop_id, status, seller_name_hash, verified_at, changed_at)
                            values (?, ?, ?, ?, ?)
                            on conflict (shop_id) do update set status = excluded.status,
                                seller_name_hash = excluded.seller_name_hash, verified_at = excluded.verified_at,
                                changed_at = excluded.changed_at
                            """, shopId, status.name(), hash, timestamp(verifiedAt), timestamp(occurredAt));
                    log(shopId, "JEKO_STATUS", current == null ? null : current.status(), status, null, null);
                    events.publishEvent(new ShopChanged(shopId));
                    return null;
                }));
    }

    /** Vrai si la vitrine affiche le badge sous ce nom. */
    boolean hasBadge(UUID shopId, String sellerName) {
        return ShopContext.run(
                shopId,
                () -> transactions.execute(
                        tx -> find(shopId).map(v -> v.badge(sellerName)).orElse(false)));
    }

    VerificationResponse view(UUID shopId) {
        return ShopContext.run(
                shopId,
                () -> transactions.execute(tx -> {
                    String name = shops.findById(shopId)
                            .flatMap(IdentityVerifications::sellerName)
                            .orElse(null);
                    return find(shopId)
                            .map(v -> new VerificationResponse(v.state(name), v.badge(name), v.verifiedAt()))
                            .orElseGet(() -> new VerificationResponse(VerificationState.NOT_VERIFIED, false, null));
                }));
    }

    /**
     * Les boutiques qui ont un compte de paiement, de la plus récemment changée à la plus ancienne. L'état se calcule
     * ici, d'où le filtre hors de la requête.
     */
    VerificationPage list(VerificationState state, int limit, int offset) {
        List<VerificationEntry> all = transactions.execute(tx -> {
            jdbc.queryForObject("select set_config('app.platform_read', 'on', true)", String.class);
            return jdbc.query(LIST, (rs, row) -> entry(rs));
        });
        List<VerificationEntry> matching = all.stream()
                .filter(entry -> state == null || entry.state() == state)
                .toList();
        List<VerificationEntry> page =
                matching.stream().skip(offset).limit(limit).toList();
        return new VerificationPage(page, matching.size(), limit, offset);
    }

    /** Confirme le nom affiché, ou retire le badge ; journalisé avec son motif. */
    VerificationResponse decide(
            UUID shopId, VerificationDecision decision, String reason, String examinedName, UUID actor) {
        String cleaned = reason == null ? "" : reason.strip();
        if (cleaned.length() < 3 || cleaned.length() > 500) {
            throw new ShopRejectedException(Reason.INVALID_MODERATION_REASON);
        }
        ShopContext.run(
                shopId,
                () -> transactions.execute(tx -> {
                    Shop shop = lock(shopId).orElseThrow(ShopSettings.ShopNotFoundException::new);
                    Verification current = find(shopId)
                            .filter(v -> v.verifiedAt() != null)
                            .orElseThrow(() -> new ShopRejectedException(Reason.VERIFICATION_NOT_ALLOWED));
                    if (decision == VerificationDecision.CONFIRM_NAME) {
                        confirm(shop, current, examinedName, cleaned, actor);
                    } else {
                        withdraw(shopId, current, cleaned, actor);
                    }
                    events.publishEvent(new ShopChanged(shopId));
                    return null;
                }));
        return view(shopId);
    }

    /** Effacement d'une boutique fermée. Le journal, sans nom, reste. */
    void erase(UUID shopId) {
        jdbc.update("delete from shop.identity_verifications where shop_id = ?", shopId);
    }

    private void confirm(Shop shop, Verification current, String examinedName, String reason, UUID actor) {
        String name = sellerName(shop).orElse(null);
        VerificationState state = current.state(name);
        boolean waiting = state == VerificationState.NAME_TO_REVIEW || state == VerificationState.WITHDRAWN;
        if (current.status() != IdentityStatus.READY || !waiting || name == null || !name.equals(examinedName)) {
            throw new ShopRejectedException(Reason.VERIFICATION_NOT_ALLOWED);
        }
        jdbc.update("""
                update shop.identity_verifications set seller_name_hash = ?, withdrawn_at = null
                where shop_id = ?
                """, hash(name), shop.getId());
        log(shop.getId(), "NAME_CONFIRMED", current.status(), current.status(), reason, actor);
    }

    private void withdraw(UUID shopId, Verification current, String reason, UUID actor) {
        if (current.withdrawnAt() != null) {
            throw new ShopRejectedException(Reason.VERIFICATION_NOT_ALLOWED);
        }
        jdbc.update(
                "update shop.identity_verifications set withdrawn_at = ? where shop_id = ?",
                timestamp(clock.instant()),
                shopId);
        log(shopId, "BADGE_WITHDRAWN", current.status(), current.status(), reason, actor);
    }

    /** Sérialise avec un changement d'informations légales, une fermeture et un effacement. */
    private Optional<Shop> lock(UUID shopId) {
        jdbc.queryForList("select id from shop.shops where id = ? for update", UUID.class, shopId);
        return shops.findById(shopId);
    }

    private Optional<Verification> find(UUID shopId) {
        return jdbc.query(SELECT, (rs, row) -> verification(rs), shopId).stream()
                .findFirst();
    }

    private void log(
            UUID shopId, String action, IdentityStatus previous, IdentityStatus next, String reason, UUID actor) {
        jdbc.update(
                """
                insert into shop.identity_verification_log
                    (id, shop_id, action, previous_status, new_status, reason, actor_account_id, created_at)
                values (?, ?, ?, ?, ?, ?, ?, ?)
                """,
                Ids.next(),
                shopId,
                action,
                previous == null ? null : previous.name(),
                next.name(),
                reason,
                actor,
                timestamp(clock.instant()));
    }

    private static VerificationEntry entry(ResultSet rs) throws SQLException {
        Verification verification = verification(rs);
        String sellerName = rs.getString("seller_name");
        VerificationState state = verification.state(sellerName);
        return new VerificationEntry(
                rs.getObject("id", UUID.class),
                rs.getString("slug"),
                rs.getString("name"),
                rs.getString("country").strip(),
                state,
                state == VerificationState.NAME_TO_REVIEW || state == VerificationState.WITHDRAWN ? sellerName : null,
                verification.verifiedAt(),
                verification.changedAt());
    }

    private static Verification verification(ResultSet rs) throws SQLException {
        return new Verification(
                IdentityStatus.valueOf(rs.getString("status")),
                rs.getString("seller_name_hash"),
                instant(rs, "verified_at"),
                instant(rs, "withdrawn_at"),
                instant(rs, "changed_at"));
    }

    private static Optional<String> sellerName(Shop shop) {
        return shop.getLegal().map(SellerLegalInfo::sellerName);
    }

    static String hash(String sellerName) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(sellerName.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp value = rs.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }

    private static Timestamp timestamp(Instant value) {
        return value == null ? null : Timestamp.from(value);
    }
}
