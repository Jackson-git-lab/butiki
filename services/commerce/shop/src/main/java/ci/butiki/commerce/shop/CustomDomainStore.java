package ci.butiki.commerce.shop;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Accès à {@code shop.custom_domains}. Toujours dans une transaction : la Row-Level Security décide des lignes. */
@Repository
class CustomDomainStore {

    private static final String SELECT = """
            select shop_id, id, host, is_primary, status, verification_token, verified_at, last_checked_at,
                   failing_since, last_problem
            from shop.custom_domains""";

    private final JdbcTemplate jdbc;

    CustomDomainStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Les domaines de la boutique courante, du plus ancien au plus récent. */
    List<CustomDomain> list(UUID shopId) {
        return jdbc.query(SELECT + " where shop_id = ? order by created_at, id", this::map, shopId);
    }

    /** Verrouille la ligne jusqu'à la fin de la transaction. */
    Optional<CustomDomain> lock(UUID shopId, UUID id) {
        return jdbc.query(SELECT + " where shop_id = ? and id = ? for update", this::map, shopId, id).stream()
                .findFirst();
    }

    /** La boutique qui sert ce domaine : seule lecture permise sans boutique courante. */
    Optional<UUID> shopServing(String host) {
        jdbc.queryForObject("select set_config('app.domain_host', ?, true)", String.class, host);
        return jdbc
                .queryForList(
                        "select shop_id from shop.custom_domains where host = ? and status in ('ACTIVE', 'FAILING')",
                        UUID.class,
                        host)
                .stream()
                .findFirst();
    }

    /** Domaines à recontrôler, toutes boutiques confondues. */
    List<Key> dueForCheck(Instant checkedBefore) {
        jdbc.queryForObject("select set_config('app.platform_read', 'on', true)", String.class);
        return jdbc.query(
                """
                select shop_id, id from shop.custom_domains
                where status <> 'DISABLED' and (last_checked_at is null or last_checked_at < ?)
                order by last_checked_at nulls first""",
                (row, n) -> new Key(row.getObject("shop_id", UUID.class), row.getObject("id", UUID.class)),
                Timestamp.from(checkedBefore));
    }

    void insert(UUID shopId, UUID id, String host, boolean primary, String token, Instant at) {
        jdbc.update("""
                insert into shop.custom_domains (shop_id, id, host, is_primary, verification_token, created_at)
                values (?, ?, ?, ?, ?, ?)""", shopId, id, host, primary, token, Timestamp.from(at));
    }

    /** Enregistre le résultat d'un contrôle. */
    void update(CustomDomain domain) {
        jdbc.update(
                """
                update shop.custom_domains
                set status = ?, verified_at = ?, last_checked_at = ?, failing_since = ?, last_problem = ?
                where shop_id = ? and id = ?""",
                domain.status().name(),
                timestamp(domain.verifiedAt()),
                timestamp(domain.lastCheckedAt()),
                timestamp(domain.failingSince()),
                domain.problems().isEmpty()
                        ? null
                        : domain.problems().stream().map(Enum::name).collect(Collectors.joining(",")),
                domain.shopId(),
                domain.id());
    }

    void makePrimary(UUID shopId, UUID id) {
        // Deux écritures : l'index d'unicité du principal est vérifié ligne par ligne.
        jdbc.update("update shop.custom_domains set is_primary = false where shop_id = ? and is_primary", shopId);
        jdbc.update("update shop.custom_domains set is_primary = true where shop_id = ? and id = ?", shopId, id);
    }

    void delete(UUID shopId, UUID id) {
        jdbc.update("delete from shop.custom_domains where shop_id = ? and id = ?", shopId, id);
    }

    void deleteAll(UUID shopId) {
        jdbc.update("delete from shop.custom_domains where shop_id = ?", shopId);
    }

    record Key(UUID shopId, UUID id) {}

    private CustomDomain map(ResultSet row, int n) throws SQLException {
        String problems = row.getString("last_problem");
        return new CustomDomain(
                row.getObject("shop_id", UUID.class),
                row.getObject("id", UUID.class),
                row.getString("host"),
                row.getBoolean("is_primary"),
                CustomDomainStatus.valueOf(row.getString("status")),
                row.getString("verification_token"),
                instant(row, "verified_at"),
                instant(row, "last_checked_at"),
                instant(row, "failing_since"),
                problems == null
                        ? List.of()
                        : Arrays.stream(problems.split(","))
                                .map(DomainProblem::valueOf)
                                .toList());
    }

    private static Instant instant(ResultSet row, String column) throws SQLException {
        Timestamp value = row.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }

    private static Timestamp timestamp(Instant value) {
        return value == null ? null : Timestamp.from(value);
    }
}
