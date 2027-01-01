package ci.butiki.commerce.shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

/** Passage entre les lignes et les objets ; le SQL et la RLS sont vérifiés sur PostgreSQL par l'application. */
class CustomDomainStoreTest {

    private static final Instant T0 = Instant.parse("2026-12-31T10:00:00Z");

    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final CustomDomainStore store = new CustomDomainStore(jdbc);
    private final UUID shopId = UUID.randomUUID();
    private final UUID id = UUID.randomUUID();

    @SuppressWarnings("unchecked")
    private CustomDomain read(String problems, Timestamp at) throws SQLException {
        ArgumentCaptor<RowMapper<CustomDomain>> mapper = ArgumentCaptor.forClass(RowMapper.class);
        when(jdbc.query(anyString(), any(RowMapper.class), eq(shopId))).thenReturn(List.of());
        store.list(shopId);
        verify(jdbc, org.mockito.Mockito.atLeastOnce()).query(anyString(), mapper.capture(), eq(shopId));

        ResultSet row = mock(ResultSet.class);
        when(row.getObject("shop_id", UUID.class)).thenReturn(shopId);
        when(row.getObject("id", UUID.class)).thenReturn(id);
        when(row.getString("host")).thenReturn("chez-awa.com");
        when(row.getBoolean("is_primary")).thenReturn(true);
        when(row.getString("status")).thenReturn("FAILING");
        when(row.getString("verification_token")).thenReturn("jeton");
        when(row.getString("last_problem")).thenReturn(problems);
        when(row.getTimestamp("failing_since")).thenReturn(at);
        return mapper.getValue().mapRow(row, 0);
    }

    @Test
    void aRowBecomesADomain() throws SQLException {
        CustomDomain domain = read("TXT_MISSING,TARGET_WRONG", Timestamp.from(T0));

        assertThat(domain.status()).isEqualTo(CustomDomainStatus.FAILING);
        assertThat(domain.primary()).isTrue();
        assertThat(domain.failingSince()).isEqualTo(T0);
        assertThat(domain.verifiedAt()).isNull();
        assertThat(domain.problems()).containsExactly(DomainProblem.TXT_MISSING, DomainProblem.TARGET_WRONG);
        assertThat(read(null, null).problems()).isEmpty();
    }

    @Test
    void aCheckResultIsWrittenWithItsProblems() {
        store.update(new CustomDomain(
                shopId,
                id,
                "chez-awa.com",
                true,
                CustomDomainStatus.FAILING,
                "jeton",
                null,
                T0,
                T0,
                List.of(DomainProblem.TXT_MISSING, DomainProblem.TARGET_WRONG)));

        verify(jdbc)
                .update(
                        contains("set status = ?"),
                        eq("FAILING"),
                        eq((Object) null),
                        eq(Timestamp.from(T0)),
                        eq(Timestamp.from(T0)),
                        eq("TXT_MISSING,TARGET_WRONG"),
                        eq(shopId),
                        eq(id));
    }

    @Test
    void thePreviousPrimaryIsClearedFirst() {
        store.makePrimary(shopId, id);
        store.delete(shopId, id);
        store.deleteAll(shopId);

        var order = org.mockito.Mockito.inOrder(jdbc);
        order.verify(jdbc).update(contains("is_primary = false"), eq(shopId));
        order.verify(jdbc).update(contains("is_primary = true"), eq(shopId), eq(id));
        order.verify(jdbc).update(contains("shop_id = ? and id = ?"), eq(shopId), eq(id));
        order.verify(jdbc).update(contains("where shop_id = ?"), eq(shopId));
    }
}
