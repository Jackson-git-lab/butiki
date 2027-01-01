package ci.butiki.commerce.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.Period;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

class ReportRetentionTest {

    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final TransactionTemplate transactions = mock(TransactionTemplate.class);
    private final ReportRetention retention = new ReportRetention(
            jdbc,
            transactions,
            new ReportProperties(5, Period.ofYears(1)),
            Clock.fixed(Instant.parse("2026-12-30T10:00:00Z"), ZoneOffset.UTC));

    ReportRetentionTest() {
        when(transactions.execute(any()))
                .thenAnswer(call -> call.<TransactionCallback<?>>getArgument(0).doInTransaction(null));
    }

    @Test
    void erasesOneYearAfterTheDecisionOrTheSendingShopByShop() {
        UUID failing = UUID.randomUUID();
        UUID next = UUID.randomUUID();
        var before = Timestamp.from(Instant.parse("2025-12-30T10:00:00Z"));
        when(jdbc.queryForList(anyString(), ArgumentMatchers.<Class<UUID>>any(), any(Object[].class)))
                .thenReturn(List.of(failing, next));
        when(jdbc.update(anyString(), eq(failing), eq(before))).thenThrow(new QueryTimeoutException("lente"));

        retention.run();

        // Sans décision, la date d'envoi fait foi : un signalement jamais traité est effacé aussi.
        verify(jdbc)
                .queryForList(
                        contains("coalesce(decided_at, created_at) < ?"),
                        ArgumentMatchers.<Class<UUID>>any(),
                        eq(before));
        verify(jdbc).update(contains("coalesce(decided_at, created_at) < ?"), eq(next), eq(before));
    }

    @Test
    void aPurgedShopLosesCommentsAndFingerprints() {
        UUID shopId = UUID.randomUUID();

        assertThat(retention.purge(shopId)).isTrue();

        verify(jdbc).update(contains("comment = null, ip_fingerprint = null"), eq(shopId));
    }
}
