package ci.butiki.commerce.shop;

import static ci.butiki.commerce.shop.CustomDomainStatus.ACTIVE;
import static ci.butiki.commerce.shop.CustomDomainStatus.DISABLED;
import static ci.butiki.commerce.shop.CustomDomainStatus.FAILING;
import static ci.butiki.commerce.shop.CustomDomainStatus.PENDING;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Passages d'un état à l'autre et choix du domaine principal. */
class CustomDomainStateTest {

    private static final Instant T0 = Instant.parse("2026-12-31T10:00:00Z");
    private static final List<DomainProblem> OK = List.of();
    private static final List<DomainProblem> LOST = List.of(DomainProblem.TXT_MISSING);
    private static final List<DomainProblem> SILENT = List.of(DomainProblem.RESOLVER_UNAVAILABLE);

    private static CustomDomain domain(CustomDomainStatus status, boolean primary) {
        return new CustomDomain(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "chez-awa.com",
                primary,
                status,
                "jeton",
                null,
                null,
                status == FAILING ? T0 : null,
                List.of());
    }

    @Test
    void anUnprovenDomainStaysPending() {
        assertThat(CustomDomains.next(domain(PENDING, true), LOST, T0).status()).isEqualTo(PENDING);
    }

    @Test
    void aProvenDomainFailsThenIsDisabledAfterSevenDays() {
        var active = CustomDomains.next(domain(PENDING, true), OK, T0);
        assertThat(active.status()).isEqualTo(ACTIVE);
        assertThat(active.verifiedAt()).isEqualTo(T0);

        var failing = CustomDomains.next(active, LOST, T0);
        assertThat(failing.status()).isEqualTo(FAILING);
        assertThat(failing.failingSince()).isEqualTo(T0);

        var stillFailing = CustomDomains.next(failing, LOST, T0.plus(Duration.ofDays(6)));
        assertThat(stillFailing.status()).isEqualTo(FAILING);
        assertThat(stillFailing.failingSince()).isEqualTo(T0);

        var disabled = CustomDomains.next(stillFailing, LOST, T0.plus(Duration.ofDays(7)));
        assertThat(disabled.status()).isEqualTo(DISABLED);
        assertThat(disabled.failingSince()).isNull();
        assertThat(CustomDomains.next(disabled, OK, T0).status()).isEqualTo(ACTIVE);
    }

    @Test
    void aSilentResolverIsNotAFailure() {
        var failing = domain(FAILING, true);

        var next = CustomDomains.next(failing, SILENT, T0.plus(Duration.ofDays(30)));

        assertThat(next.status()).isEqualTo(FAILING);
        assertThat(next.lastCheckedAt()).isNull();
        assertThat(CustomDomains.next(domain(ACTIVE, true), SILENT, T0).status())
                .isEqualTo(ACTIVE);
    }

    @Test
    void theChosenDomainLeadsWhileItIsServed() {
        var chosen = domain(PENDING, true);
        var other = domain(ACTIVE, false);

        assertThat(CustomDomains.effectivePrimary(List.of(chosen, other))).contains(other);
        assertThat(CustomDomains.effectivePrimary(List.of(chosen))).isEmpty();
        var served = domain(FAILING, true);
        assertThat(CustomDomains.effectivePrimary(List.of(other, served))).contains(served);
    }
}
