package ci.butiki.commerce.shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ci.butiki.commerce.tenancy.ShopContext;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;

class DomainControllersTest {

    private final CustomDomains domains = mock(CustomDomains.class);
    private final DomainCheckLimiter limiter = mock(DomainCheckLimiter.class);
    private final PublicShops shops = mock(PublicShops.class);
    private final CustomDomainController owner = new CustomDomainController(domains, limiter);
    private final PublicDomainController visitor = new PublicDomainController(domains, shops);
    private final UUID shopId = UUID.randomUUID();
    private final UUID domainId = UUID.randomUUID();
    private final DomainsResponse overview = new DomainsResponse(true, "boutiques.butiki.ci", List.of(), List.of());

    @Test
    void everyWriteAnswersWithTheDomainsOfTheCurrentShop() {
        when(domains.overview(shopId)).thenReturn(overview);
        when(limiter.acquire(shopId)).thenReturn(Optional.empty());

        ShopContext.run(shopId, () -> {
            assertThat(owner.listDomains(shopId)).isSameAs(overview);
            assertThat(owner.addDomain(shopId, new AddDomainRequest("chez-awa.com")))
                    .isSameAs(overview);
            assertThat(owner.checkDomain(shopId, domainId)).isSameAs(overview);
            assertThat(owner.setPrimaryDomain(shopId, domainId)).isSameAs(overview);
            assertThat(owner.removeDomain(shopId, domainId)).isSameAs(overview);
        });

        verify(domains).add(shopId, "chez-awa.com");
        verify(domains).verify(shopId, domainId);
        verify(domains).makePrimary(shopId, domainId);
        verify(domains).remove(shopId, domainId);
    }

    @Test
    void anExhaustedShopIsToldWhenToRetry() {
        when(limiter.acquire(shopId)).thenReturn(Optional.of(Duration.ofSeconds(90)));

        assertThatThrownBy(() -> ShopContext.run(shopId, () -> {
                    owner.checkDomain(shopId, domainId);
                }))
                .isInstanceOfSatisfying(CustomDomainRejectedException.class, e -> {
                    assertThat(e.getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
                    assertThat(e.getHeaders().getFirst(HttpHeaders.RETRY_AFTER)).isEqualTo("90");
                });
        verify(domains, never()).verify(shopId, domainId);
    }

    @Test
    void aServedHostLeadsToItsShop() {
        when(domains.shopServing("www.chez-awa.com")).thenReturn(Optional.of(shopId));
        when(domains.primaryHost(shopId)).thenReturn(Optional.of("chez-awa.com"));
        when(shops.slugOf(shopId)).thenReturn(Optional.of("chez-awa"));

        var found = visitor.publicDomain("www.chez-awa.com");

        assertThat(found.getBody()).isEqualTo(new PublicDomainResponse("chez-awa", "chez-awa.com"));
        assertThat(found.getHeaders().getCacheControl()).contains("max-age=60");
        assertThat(visitor.publicDomain("inconnu.com").getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }
}
