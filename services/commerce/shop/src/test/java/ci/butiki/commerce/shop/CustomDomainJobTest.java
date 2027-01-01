package ci.butiki.commerce.shop;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CustomDomainJobTest {

    private static final Instant T0 = Instant.parse("2026-12-31T10:00:00Z");

    @Test
    void domainsAreCheckedAgainExceptThoseOfClosedShops() {
        var domains = mock(CustomDomains.class);
        var closed = new CustomDomainStore.Key(UUID.randomUUID(), UUID.randomUUID());
        var broken = new CustomDomainStore.Key(UUID.randomUUID(), UUID.randomUUID());
        var open = new CustomDomainStore.Key(UUID.randomUUID(), UUID.randomUUID());
        when(domains.dueForCheck(T0.minus(Duration.ofDays(1)))).thenReturn(List.of(closed, broken, open));
        when(domains.closed(closed.shopId())).thenReturn(true);
        when(domains.recheck(broken.shopId(), broken.id())).thenThrow(new IllegalStateException("base indisponible"));
        var properties = new CustomDomainProperties(List.of(), List.of(), Duration.ofSeconds(1), Duration.ofDays(1));

        new CustomDomainJob(domains, properties, Clock.fixed(T0, ZoneOffset.UTC)).run();

        verify(domains, never()).recheck(closed.shopId(), closed.id());
        // L'échec d'un domaine ne retient pas le suivant.
        verify(domains).recheck(open.shopId(), open.id());
    }
}
