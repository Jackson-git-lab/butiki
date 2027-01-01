package ci.butiki.commerce.shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ci.butiki.commerce.shop.ShopRejectedException.Reason;
import ci.butiki.commerce.tenancy.Country;
import ci.butiki.commerce.tenancy.ShopLifecycle;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

/** Fermeture, réouverture et effacement d'une boutique : règles et délais, sans base ni serveur. */
class ShopClosuresUnitTest {

    private static final Instant T0 = Instant.parse("2026-12-29T10:00:00Z");

    private static final SellerLegalInfo LEGAL = new SellerLegalInfo(
            "Awa Koné", "Cocody Riviera 2, Abidjan", "awa@example.com", "+2250712345678", null, null, null, true);

    private final UUID shopId = UUID.randomUUID();
    private final UUID owner = UUID.randomUUID();
    private final Shop shop =
            new Shop(shopId, "chez-awa", "Chez Awa", ShopCategory.FOOD, ShopTemplate.GROCERY, Country.CI, owner);

    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final TransactionTemplate transactions = mock(TransactionTemplate.class);
    private final ShopRepository shops = mock(ShopRepository.class);
    private final ShopOutbox outbox = mock(ShopOutbox.class);
    private final ShopLifecycle module = mock(ShopLifecycle.class);
    private final CustomDomainStore domains = mock(CustomDomainStore.class);
    private final IdentityVerifications verifications = mock(IdentityVerifications.class);
    private final List<Object> events = new ArrayList<>();
    private Instant now = T0;

    private final Clock clock = new Clock() {
        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    };

    private final ShopClosures closures = new ShopClosures(
            jdbc,
            transactions,
            shops,
            outbox,
            List.of(module),
            events::add,
            new ClosureProperties(Duration.ofDays(30), Duration.ofDays(7), Duration.ofDays(1)),
            clock,
            domains,
            verifications);

    @BeforeEach
    @SuppressWarnings("unchecked")
    void repository() {
        when(transactions.execute(any()))
                .thenAnswer(call -> ((TransactionCallback<Object>) call.getArgument(0)).doInTransaction(null));
        when(shops.findById(shopId)).thenReturn(Optional.of(shop));
        when(shops.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        when(module.purge(shopId)).thenReturn(true);
        shop.changeLegal(LEGAL);
    }

    private void close() {
        closures.close(shopId, "Chez Awa", owner);
    }

    /** Paiements a confirmé, sans passer par la requête SQL. */
    private void settle() {
        org.springframework.test.util.ReflectionTestUtils.setField(shop, "paymentsSettledAt", now);
    }

    private void after(int days) {
        now = T0.plus(Duration.ofDays(days));
        closures.advance(shopId);
    }

    @Test
    void anOrderInProgressRefusesTheClosureWithAConflict() {
        when(module.blocksClosure(shopId)).thenReturn(true);

        assertThatThrownBy(this::close).isInstanceOfSatisfying(ShopRejectedException.class, e -> {
            assertThat(e.reason()).isEqualTo(Reason.ORDERS_IN_PROGRESS);
            var response = new ShopErrors().rejected(e);
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
            assertThat(response.getBody().getProperties()).containsEntry("code", "shop.orders-in-progress");
        });
        assertThat(shop.getStatus()).isEqualTo(ShopStatus.DRAFT);
        verify(module, never()).closed(any(), any());
        verify(outbox, never()).publish(any(), any(), any(), any());
    }

    @Test
    void theNameMustBeTypedAgain() {
        assertThatThrownBy(() -> closures.close(shopId, "Chez", owner))
                .isInstanceOfSatisfying(
                        ShopRejectedException.class, e -> assertThat(e.reason()).isEqualTo(Reason.NAME_MISMATCH));
        assertThat(shop.getStatus()).isEqualTo(ShopStatus.DRAFT);
    }

    @Test
    void closingHidesTheShopStopsTheModulesAndTellsPaymentsOnce() {
        var response = closures.close(shopId, " Chez Awa ", owner);
        close();

        assertThat(shop.getStatus()).isEqualTo(ShopStatus.CLOSED);
        assertThat(response.purgeAt()).isEqualTo(T0.plus(Duration.ofDays(30)));
        assertThat(response.purged()).isFalse();
        verify(module).closed(shopId, owner.toString());
        verify(outbox).publish(shopId, ShopClosures.CLOSED_EVENT, Map.of("closedAt", T0.toString()), T0);
        assertThatThrownBy(() -> shop.changeLegal(LEGAL)).isInstanceOf(ShopRejectedException.class);
        assertThatThrownBy(() -> shop.publish(now)).isInstanceOf(ShopRejectedException.class);
    }

    @Test
    void theClosureIsSentAgainEveryDayUntilPaymentsConfirms() {
        close();

        now = T0.plus(Duration.ofHours(23));
        closures.advance(shopId);
        after(1);
        settle();
        after(3);

        verify(outbox, times(2))
                .publish(any(), org.mockito.ArgumentMatchers.eq(ShopClosures.CLOSED_EVENT), any(), any());
    }

    @Test
    @SuppressWarnings("unchecked")
    void theOwnerIsWarnedThenTheDataIsErasedAfterThirtyDaysOnly() {
        close();
        settle();

        after(22);
        verify(outbox, never())
                .publish(any(), org.mockito.ArgumentMatchers.eq(ShopClosures.PURGE_ANNOUNCED_EVENT), any(), any());
        after(23);
        ArgumentCaptor<Map<String, ?>> data = ArgumentCaptor.forClass(Map.class);
        verify(outbox)
                .publish(
                        org.mockito.ArgumentMatchers.eq(shopId),
                        org.mockito.ArgumentMatchers.eq(ShopClosures.PURGE_ANNOUNCED_EVENT),
                        data.capture(),
                        any());
        assertThat(data.getValue().get("purgeAt"))
                .isEqualTo(T0.plus(Duration.ofDays(30)).toString());

        after(29);
        verify(module, never()).purge(any());
        assertThat(shop.getLegal()).isPresent();

        after(30);
        verify(module).purge(shopId);
        verify(verifications).erase(shopId);
        assertThat(shop.getLegal()).isEmpty();
        assertThat(shop.getPurgedAt()).contains(now);
        assertThat(shop.getStatus()).isEqualTo(ShopStatus.CLOSED);
    }

    @Test
    void nothingIsErasedWhileMoneyIsStillDue() {
        close();

        after(23);
        after(90);

        verify(module, never()).purge(any());
        assertThat(shop.getLegal()).isPresent();
    }

    @Test
    void aFailedModuleIsTriedAgain() {
        close();
        settle();
        when(module.purge(shopId)).thenReturn(false);
        after(23);
        after(30);
        assertThat(shop.getPurgedAt()).isEmpty();
        assertThat(shop.getLegal()).isPresent();

        when(module.purge(shopId)).thenReturn(true);
        after(31);
        assertThat(shop.getPurgedAt()).isPresent();
    }

    @Test
    void theTeamReopensWithinThirtyDays() {
        close();
        settle();
        now = T0.plus(Duration.ofDays(29));

        boolean paymentClosed = closures.reopen(shopId, "Fermée par erreur", UUID.randomUUID());

        assertThat(paymentClosed).isTrue();
        assertThat(shop.getStatus()).isEqualTo(ShopStatus.DRAFT);
        assertThat(shop.getClosedAt()).isEmpty();
        assertThat(shop.getPaymentsSettledAt()).isEmpty();
        verify(module).reopened(org.mockito.ArgumentMatchers.eq(shopId), any());
        verify(outbox).publish(any(), org.mockito.ArgumentMatchers.eq(ShopClosures.REOPENED_EVENT), any(), any());
    }

    @Test
    void reopeningIsRefusedWhenTooLateOrNotClosed() {
        assertNotReopenable();
        close();
        now = T0.plus(Duration.ofDays(30));

        assertNotReopenable();
        assertThat(shop.getStatus()).isEqualTo(ShopStatus.CLOSED);
    }

    private void assertNotReopenable() {
        assertThatThrownBy(() -> closures.reopen(shopId, "Demande du commerçant", UUID.randomUUID()))
                .isInstanceOfSatisfying(
                        ShopRejectedException.class, e -> assertThat(e.reason()).isEqualTo(Reason.NOT_REOPENABLE));
    }
}
