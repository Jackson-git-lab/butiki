package ci.butiki.commerce.subscriptions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ci.butiki.commerce.subscriptions.AdminPlanViews.AdminAvailabilityRequest;
import ci.butiki.commerce.subscriptions.AdminPlanViews.AdminPriceRequest;
import ci.butiki.commerce.subscriptions.Plans.Plan;
import ci.butiki.commerce.subscriptions.SubscriptionRejectedException.Reason;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.oauth2.jwt.Jwt;

class AdminPlansTest {

    private static final Instant NOW = Instant.parse("2026-12-17T08:00:00Z");
    private static final Plan PRO = new Plan("PRO", "Pro", 1000, 3, 1, true, Set.of("TEAM", "CUSTOM_DOMAIN"));

    private boolean duplicate;
    private final FakeJdbc jdbc = new FakeJdbc() {
        @Override
        public int update(String statement, Object... args) {
            if (duplicate && statement.contains("plan_prices")) {
                throw new DuplicateKeyException("pk_plan_prices");
            }
            return super.update(statement, args);
        }
    };
    private final Plans plans = mock(Plans.class);
    private final SubscriptionProperties properties = new SubscriptionProperties(14, 7, 5, "k", "k", Map.of());
    private final AdminPlans service = new AdminPlans(plans, jdbc, properties, Clock.fixed(NOW, ZoneOffset.UTC));
    private final AdminPlanController controller = new AdminPlanController(service);
    private final UUID actor = UUID.randomUUID();
    private final Jwt jwt = Jwt.withTokenValue("t")
            .header("alg", "none")
            .subject(actor.toString())
            .build();

    @BeforeEach
    void setUp() {
        // La ligne de l'offre verrouillée (active), et le nombre de prix déjà présents dans la devise.
        jdbc.list = List.of(true);
        jdbc.scalar = 1;
        when(plans.find("PRO")).thenReturn(Optional.of(PRO));
        when(plans.all()).thenReturn(List.of(PRO));
        when(plans.activeCodes()).thenReturn(Set.of());
    }

    private static void refused(ThrowingCallable call, Reason reason) {
        assertThatThrownBy(call)
                .isInstanceOfSatisfying(
                        SubscriptionRejectedException.class,
                        e -> assertThat(e.reason()).isEqualTo(reason));
    }

    @Test
    void theListShowsPlansPricesCurrenciesAndTheTrial() {
        when(plans.currentAndUpcomingPrices("PRO", NOW))
                .thenReturn(List.of(
                        new Plans.Price("XOF", 15000, NOW.minusSeconds(1)),
                        new Plans.Price("XOF", 16000, NOW.plusSeconds(1))));

        var response = controller.listAdminPlans();

        assertThat(response.getHeaders().getCacheControl()).isEqualTo("no-store");
        var body = response.getBody();
        assertThat(body.trialDays()).isEqualTo(14);
        assertThat(body.noticeDays()).isEqualTo(30);
        assertThat(body.currencies())
                .extracting(c -> c.code())
                .containsExactly("XOF", "XAF", "GNF", "GMD", "SLE", "UGX");
        var plan = body.plans().getFirst();
        assertThat(plan.active()).isFalse();
        assertThat(plan.features()).containsExactly("CSV_IMPORT", "CUSTOM_DOMAIN", "TEAM");
        assertThat(plan.prices()).extracting(p -> p.upcoming()).containsExactly(false, true);
    }

    @Test
    void aNewPriceIsAnnouncedThirtyDaysAheadAndLogged() {
        Instant from = NOW.plus(Duration.ofDays(30));
        when(plans.price("PRO", "XOF", NOW)).thenReturn(Optional.of(15000L));

        controller.addAdminPlanPrice("PRO", new AdminPriceRequest("XOF", 16000L, from, " Nouveau tarif "), jwt);

        assertThat(jdbc.sql).anyMatch(q -> q.startsWith("insert into subscriptions.plan_prices"));
        int journal = jdbc.sql.size() - 1;
        assertThat(jdbc.sql.get(journal)).contains("subscriptions.plan_changes");
        assertThat(jdbc.arguments.get(journal))
                .contains("PRO", "PRICE_ADDED", "Nouveau tarif", actor)
                .anyMatch(a -> String.valueOf(a).contains("15000"))
                .anyMatch(a -> String.valueOf(a).contains("16000"));
    }

    @Test
    void aShorterNoticeIsRefused() {
        Instant tooSoon = NOW.plus(Duration.ofDays(30)).minusSeconds(1);

        refused(() -> service.addPrice("PRO", "XOF", 1L, tooSoon, "motif", actor), Reason.PRICE_NOTICE);
        refused(() -> service.addPrice("PRO", "XOF", 1L, null, "motif", actor), Reason.PRICE_NOTICE);

        assertThat(jdbc.sql).noneMatch(q -> q.startsWith("insert"));
    }

    @Test
    void theFirstPriceOfACurrencyAppliesAtOnceButNeverInThePast() {
        jdbc.scalar = 0;

        service.addPrice("PRO", "GNF", 150000L, null, "ouverture", actor);

        assertThat(jdbc.arguments).anyMatch(a -> a.contains("GNF") && a.contains(java.sql.Timestamp.from(NOW)));
        refused(
                () -> service.addPrice("PRO", "GNF", 1L, NOW.minusSeconds(1), "motif", actor),
                Reason.INVALID_PLAN_CHANGE);
    }

    @Test
    void invalidChangesAreRefused() {
        Instant from = NOW.plus(Duration.ofDays(40));
        refused(() -> service.addPrice("PRO", "EUR", 1L, from, "motif", actor), Reason.INVALID_PLAN_CHANGE);
        refused(() -> service.addPrice("PRO", "XOF", 0L, from, "motif", actor), Reason.INVALID_PLAN_CHANGE);
        refused(() -> service.addPrice("PRO", "XOF", null, from, "motif", actor), Reason.INVALID_PLAN_CHANGE);
        refused(() -> service.addPrice("PRO", "XOF", 1_000_000_001L, from, "motif", actor), Reason.INVALID_PLAN_CHANGE);
        refused(() -> service.addPrice("PRO", "XOF", 1L, from, " a ", actor), Reason.INVALID_PLAN_CHANGE);
        refused(() -> service.addPrice("PRO", "XOF", 1L, from, null, actor), Reason.INVALID_PLAN_CHANGE);
        refused(
                () -> service.addPrice("PRO", "XOF", 1L, NOW.plus(Duration.ofDays(400)), "motif", actor),
                Reason.INVALID_PLAN_CHANGE);
        refused(() -> service.setAvailability("PRO", null, "motif", actor), Reason.INVALID_PLAN_CHANGE);
        refused(() -> controller.addAdminPlanPrice("PRO", null, jwt), Reason.INVALID_PLAN_CHANGE);
        refused(() -> controller.setAdminPlanAvailability("PRO", null, jwt), Reason.INVALID_PLAN_CHANGE);

        jdbc.list = List.of();
        refused(() -> service.addPrice("ABSENTE", "XOF", 1L, from, "motif", actor), Reason.PLAN_NOT_FOUND);
    }

    @Test
    void twoPricesCannotStartAtTheSameDate() {
        duplicate = true;

        refused(
                () -> service.addPrice("PRO", "XOF", 1L, NOW.plus(Duration.ofDays(40)), "motif", actor),
                Reason.PRICE_EXISTS);
    }

    @Test
    void aPlanWithoutPriceInForceCannotBeOffered() {
        jdbc.list = List.of(false);
        when(plans.currentAndUpcomingPrices(eq("PRO"), any()))
                .thenReturn(List.of(new Plans.Price("XOF", 1, NOW.plusSeconds(1))));

        refused(() -> service.setAvailability("PRO", true, "ouverture", actor), Reason.PLAN_WITHOUT_PRICE);

        assertThat(jdbc.sql).noneMatch(q -> q.startsWith("update"));
    }

    @Test
    void offeringAPlanIsLogged() {
        jdbc.list = List.of(false);
        when(plans.currentAndUpcomingPrices(eq("PRO"), any())).thenReturn(List.of(new Plans.Price("XOF", 15000, NOW)));

        var response = controller.setAdminPlanAvailability("PRO", new AdminAvailabilityRequest(true, "ouverture"), jwt);

        assertThat(response.getBody().active()).isTrue();
        assertThat(jdbc.sql).anyMatch(q -> q.startsWith("update subscriptions.plans"));
        assertThat(jdbc.arguments.get(jdbc.arguments.size() - 1)).contains("ACTIVATED", actor);
    }

    @Test
    void withdrawingIsLoggedButNotForTheDefaultPlanNorWithoutChange() {
        service.setAvailability("PRO", true, "motif", actor);
        assertThat(jdbc.sql).noneMatch(q -> q.startsWith("update") || q.contains("plan_changes"));

        service.setAvailability("PRO", false, "retrait", actor);
        assertThat(jdbc.arguments.get(jdbc.arguments.size() - 1)).contains("DEACTIVATED");

        refused(() -> service.setAvailability(Plans.DEFAULT, false, "retrait", actor), Reason.DEFAULT_PLAN);
    }

    @Test
    void anUnreadableBodyHasTheSameCode() {
        var response = new AdminPlanErrors().unreadable(null);

        assertThat(response.getStatusCode().value()).isEqualTo(400);
        assertThat(response.getBody().getProperties()).containsEntry("code", "plans.change-invalid");
    }
}
