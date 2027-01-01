package ci.butiki.commerce.shop;

import static ci.butiki.commerce.shop.CustomDomainStatus.ACTIVE;
import static ci.butiki.commerce.shop.CustomDomainStatus.FAILING;
import static ci.butiki.commerce.shop.CustomDomainStatus.PENDING;
import static ci.butiki.commerce.tenancy.PlanLimits.CUSTOM_DOMAIN;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ci.butiki.commerce.tenancy.Country;
import ci.butiki.commerce.tenancy.PlanLimits;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

/** Saisie, contrôle, principal et retrait des domaines : règles et événements, sans base ni DNS. */
class CustomDomainsServiceTest {

    private static final Instant T0 = Instant.parse("2026-12-31T10:00:00Z");

    private static final SellerLegalInfo LEGAL = new SellerLegalInfo(
            "Awa Koné", "Cocody Riviera 2, Abidjan", "awa@example.com", "+2250712345678", null, null, null, true);

    private final UUID shopId = UUID.randomUUID();
    private final Shop shop = new Shop(
            shopId, "chez-awa", "Chez Awa", ShopCategory.FOOD, ShopTemplate.GROCERY, Country.CI, UUID.randomUUID());

    private final CustomDomainStore store = mock(CustomDomainStore.class);
    private final DomainCheck check = mock(DomainCheck.class);
    private final TransactionTemplate transactions = mock(TransactionTemplate.class);
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final ShopRepository shops = mock(ShopRepository.class);
    private final ShopOutbox outbox = mock(ShopOutbox.class);
    private final PlanLimits plan = mock(PlanLimits.class);
    private final List<Object> events = new ArrayList<>();
    private CustomDomains domains;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void service() {
        ObjectProvider<PlanLimits> plans = mock(ObjectProvider.class);
        when(plans.getObject()).thenReturn(plan);
        when(plan.includes(shopId, CUSTOM_DOMAIN)).thenReturn(true);
        when(transactions.execute(any()))
                .thenAnswer(call -> ((TransactionCallback<Object>) call.getArgument(0)).doInTransaction(null));
        when(shops.findById(shopId)).thenReturn(Optional.of(shop));
        ApplicationEventPublisher publisher = events::add;
        domains = new CustomDomains(
                store,
                check,
                transactions,
                jdbc,
                shops,
                outbox,
                publisher,
                plans,
                Clock.fixed(T0, ZoneOffset.UTC),
                new ShopProperties("http://identity:8081", "jeton", "Butiki.CI"),
                new CustomDomainProperties(
                        List.of("203.0.113.10"), List.of("192.0.2.1"), Duration.ofSeconds(1), Duration.ofDays(1)));
    }

    private CustomDomain domain(String host, CustomDomainStatus status, boolean primary) {
        return new CustomDomain(
                shopId,
                UUID.randomUUID(),
                host,
                primary,
                status,
                "jeton",
                status == PENDING ? null : T0,
                null,
                status == FAILING ? T0 : null,
                List.of());
    }

    private void stored(CustomDomain... all) {
        when(store.list(shopId)).thenReturn(List.of(all));
        for (CustomDomain domain : all) {
            when(store.lock(shopId, domain.id())).thenReturn(Optional.of(domain));
        }
    }

    private static void refused(Runnable action, HttpStatus status, String code) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(CustomDomainRejectedException.class, e -> {
            assertThat(e.getStatusCode()).isEqualTo(status);
            assertThat(e.getBody().getProperties()).containsEntry("code", code);
        });
    }

    @Test
    void theOverviewTellsWhatToPointAndWhichDomainLeads() {
        var pending = domain("chez-awa.com", PENDING, true);
        var served = domain("www.chez-awa.com", ACTIVE, false);
        stored(pending, served);

        var overview = domains.overview(shopId);

        assertThat(overview.available()).isTrue();
        assertThat(overview.cnameTarget()).isEqualTo("boutiques.butiki.ci");
        assertThat(overview.addresses()).containsExactly("203.0.113.10");
        assertThat(overview.domains()).extracting(CustomDomainResponse::primary).containsExactly(false, true);
        assertThat(overview.domains().getFirst().txtName()).isEqualTo("_butiki.chez-awa.com");
        assertThat(overview.domains().getFirst().txtValue()).isEqualTo("butiki-verification=jeton");
        assertThat(overview.domains().getFirst().ownershipVerified()).isNull();
    }

    @Test
    void theFirstDomainIsAddedAsPrimaryAndTheSecondIsNot() {
        stored();

        domains.add(shopId, "WWW.Chez-Awa.com");

        verify(store).insert(eq(shopId), any(), eq("www.chez-awa.com"), eq(true), anyString(), eq(T0));

        stored(domain("www.chez-awa.com", PENDING, true));
        domains.add(shopId, "chez-awa.com");

        verify(store).insert(eq(shopId), any(), eq("chez-awa.com"), eq(false), anyString(), eq(T0));
    }

    @Test
    void anAdditionIsRefusedWithItsReason() {
        stored(domain("chez-awa.com", PENDING, true), domain("www.chez-awa.com", PENDING, false));

        refused(() -> domains.add(shopId, "pas un domaine"), HttpStatus.BAD_REQUEST, "domain.invalid");
        refused(() -> domains.add(shopId, "chez-awa.com"), HttpStatus.CONFLICT, "domain.already-added");
        refused(() -> domains.add(shopId, "autre.com"), HttpStatus.CONFLICT, "domain.limit-reached");

        when(plan.includes(shopId, CUSTOM_DOMAIN)).thenReturn(false);
        refused(() -> domains.add(shopId, "autre.com"), HttpStatus.FORBIDDEN, "plan.feature-unavailable");
        verify(store, never()).insert(any(), any(), anyString(), anyBoolean(), anyString(), any());
    }

    @Test
    void aClosedShopCannotAddADomain() {
        shop.close(T0);

        assertThatThrownBy(() -> domains.add(shopId, "chez-awa.com")).isInstanceOf(ShopRejectedException.class);
        assertThat(domains.closed(shopId)).isTrue();
        assertThat(domains.closed(UUID.randomUUID())).isTrue();
    }

    @Test
    void aSuccessfulCheckServesTheDomain() {
        var pending = domain("chez-awa.com", PENDING, true);
        stored(pending);
        when(check.check("chez-awa.com", "jeton")).thenReturn(List.of());

        domains.verify(shopId, pending.id());

        var saved = ArgumentCaptor.forClass(CustomDomain.class);
        verify(store).update(saved.capture());
        assertThat(saved.getValue().status()).isEqualTo(ACTIVE);
        assertThat(events).containsExactly(new ShopChanged(shopId));
    }

    @Test
    void aDomainServedElsewhereStaysPending() {
        var pending = domain("chez-awa.com", PENDING, true);
        stored(pending);
        when(check.check("chez-awa.com", "jeton")).thenReturn(List.of());
        doThrow(new DuplicateKeyException("uq")).doNothing().when(store).update(any());

        domains.verify(shopId, pending.id());

        var saved = ArgumentCaptor.forClass(CustomDomain.class);
        verify(store, org.mockito.Mockito.times(2)).update(saved.capture());
        assertThat(saved.getValue().status()).isEqualTo(PENDING);
        assertThat(saved.getValue().problems()).containsExactly(DomainProblem.TAKEN);
        assertThat(events).isEmpty();
    }

    @Test
    void aFailureIsAnnouncedToTheMerchantOnce() {
        shop.changeLegal(LEGAL);
        var active = domain("chez-awa.com", ACTIVE, true);
        stored(active);
        when(check.check("chez-awa.com", "jeton")).thenReturn(List.of(DomainProblem.TXT_MISSING));

        assertThat(domains.recheck(shopId, active.id())).isTrue();

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> data = ArgumentCaptor.forClass(Map.class);
        verify(outbox).publish(eq(shopId), eq(CustomDomains.FAILING_EVENT), data.capture(), eq(T0));
        assertThat(data.getValue())
                .containsEntry("host", "chez-awa.com")
                .containsEntry("shopName", "Chez Awa")
                .containsEntry("disabledFrom", "2027-01-07T10:00:00Z")
                .containsEntry("merchant", Map.of("phone", "+2250712345678", "email", "awa@example.com"));
    }

    @Test
    void anUnknownDomainIsReported() {
        UUID unknown = UUID.randomUUID();

        assertThat(domains.recheck(shopId, unknown)).isFalse();
        refused(() -> domains.verify(shopId, unknown), HttpStatus.NOT_FOUND, "domain.unknown");
        refused(() -> domains.makePrimary(shopId, unknown), HttpStatus.NOT_FOUND, "domain.unknown");
        refused(() -> domains.remove(shopId, unknown), HttpStatus.NOT_FOUND, "domain.unknown");
    }

    @Test
    void onlyAServedDomainBecomesPrimary() {
        var pending = domain("chez-awa.com", PENDING, true);
        var served = domain("www.chez-awa.com", ACTIVE, false);
        stored(pending, served);

        refused(() -> domains.makePrimary(shopId, pending.id()), HttpStatus.CONFLICT, "domain.not-active");
        domains.makePrimary(shopId, served.id());

        verify(store).makePrimary(shopId, served.id());
        assertThat(events).containsExactly(new ShopChanged(shopId));
    }

    @Test
    void removingThePrimaryPromotesTheOtherDomain() {
        var primary = domain("chez-awa.com", ACTIVE, true);
        var other = domain("www.chez-awa.com", ACTIVE, false);
        stored(primary, other);
        when(store.list(shopId)).thenReturn(List.of(other));

        domains.remove(shopId, primary.id());

        verify(store).delete(shopId, primary.id());
        verify(store).makePrimary(shopId, other.id());
        assertThat(events).containsExactly(new ShopChanged(shopId));
    }

    @Test
    void theDomainIsOnlyAnnouncedWhileThePlanIncludesIt() {
        stored(domain("chez-awa.com", ACTIVE, true));

        assertThat(domains.primaryHost(shopId)).contains("chez-awa.com");
        assertThat(domains.entitledShop(shopId)).isTrue();

        when(plan.includes(shopId, CUSTOM_DOMAIN)).thenReturn(false);
        assertThat(domains.primaryHost(shopId)).isEmpty();
        assertThat(domains.entitledShop(shopId)).isFalse();
    }

    @Test
    void onlyAWellFormedHostIsLookedUp() {
        when(store.shopServing("chez-awa.com")).thenReturn(Optional.of(shopId));
        var due = List.of(new CustomDomainStore.Key(shopId, UUID.randomUUID()));
        when(store.dueForCheck(T0)).thenReturn(due);

        assertThat(domains.shopServing("Chez-Awa.com")).contains(shopId);
        assertThat(domains.shopServing("https://chez-awa.com/")).isEmpty();
        assertThat(domains.shopServing("chez-awa.butiki.ci")).isEmpty();
        assertThat(domains.dueForCheck(T0)).isEqualTo(due);
    }
}
