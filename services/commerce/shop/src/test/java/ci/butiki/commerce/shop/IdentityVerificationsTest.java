package ci.butiki.commerce.shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.when;

import ci.butiki.commerce.shop.IdentityVerifications.Verification;
import ci.butiki.commerce.shop.ShopRejectedException.Reason;
import ci.butiki.commerce.shop.VerificationViews.DecisionRequest;
import ci.butiki.commerce.tenancy.Country;
import ci.butiki.commerce.tenancy.ShopContext;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.invocation.Invocation;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

/** Vérification du vendeur : badge, messages de Paiements et décisions de l'équipe, sans base ni serveur. */
class IdentityVerificationsTest {

    private static final Instant NOW = Instant.parse("2027-01-01T10:00:00Z");
    private static final Instant BEFORE = NOW.minusSeconds(3600);
    private static final String NAME = "Awa Koné";

    private final UUID shopId = UUID.randomUUID();
    private final UUID actor = UUID.randomUUID();
    private final Shop shop = new Shop(
            shopId, "chez-awa", "Chez Awa", ShopCategory.FOOD, ShopTemplate.GROCERY, Country.CI, UUID.randomUUID());

    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final TransactionTemplate transactions = mock(TransactionTemplate.class);
    private final ShopRepository shops = mock(ShopRepository.class);
    private final List<Object> events = new ArrayList<>();
    private final IdentityVerifications verifications =
            new IdentityVerifications(jdbc, transactions, shops, events::add, Clock.fixed(NOW, ZoneOffset.UTC));

    private Verification stored;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void repository() {
        when(transactions.execute(any()))
                .thenAnswer(call -> ((TransactionCallback<Object>) call.getArgument(0)).doInTransaction(null));
        when(shops.findById(shopId)).thenReturn(Optional.of(shop));
        when(jdbc.query(eq(IdentityVerifications.SELECT), any(RowMapper.class), eq(shopId)))
                .thenAnswer(call -> stored == null ? List.of() : List.of(stored));
    }

    private void named(String name) {
        shop.changeLegal(new SellerLegalInfo(
                name, "Cocody Riviera 2, Abidjan", "awa@example.com", "+2250712345678", null, null, null, true));
    }

    private static Verification ready(String hashedName, Instant withdrawnAt) {
        return new Verification(
                IdentityStatus.READY,
                hashedName == null ? null : IdentityVerifications.hash(hashedName),
                BEFORE,
                withdrawnAt,
                BEFORE);
    }

    /** Les écritures SQL demandées, avec leurs valeurs. */
    private List<List<Object>> writes(String start) {
        return mockingDetails(jdbc).getInvocations().stream()
                .filter(call -> call.getMethod().getName().equals("update"))
                .map(Invocation::getArguments)
                .filter(arguments -> ((String) arguments[0]).strip().startsWith(start))
                .map(arguments -> java.util.Arrays.asList(arguments).subList(1, arguments.length))
                .toList();
    }

    @Test
    void theBadgeCoversOnlyTheVerifiedNameOnAnActiveAccount() {
        Verification verification = ready(NAME, null);
        assertThat(verification.badge(NAME)).isTrue();
        assertThat(verification.state(NAME)).isEqualTo(VerificationState.VERIFIED);
        assertThat(verification.badge("Autre Nom")).isFalse();
        assertThat(verification.state("Autre Nom")).isEqualTo(VerificationState.NAME_TO_REVIEW);
        assertThat(verification.badge(null)).isFalse();
        assertThat(verification.state(null)).isEqualTo(VerificationState.NAME_TO_REVIEW);

        assertThat(ready(null, null).state(null)).isEqualTo(VerificationState.VERIFIED);
        assertThat(ready(null, null).badge(null)).isFalse();
        assertThat(ready(null, null).state(NAME)).isEqualTo(VerificationState.NAME_TO_REVIEW);

        assertThat(ready(NAME, NOW).badge(NAME)).isFalse();
        assertThat(ready(NAME, NOW).state(NAME)).isEqualTo(VerificationState.WITHDRAWN);

        for (var expected : new Object[][] {
            {IdentityStatus.NONE, VerificationState.NOT_VERIFIED},
            {IdentityStatus.PENDING, VerificationState.PENDING},
            {IdentityStatus.SUSPENDED, VerificationState.SUSPENDED}
        }) {
            var other = new Verification(
                    (IdentityStatus) expected[0], IdentityVerifications.hash(NAME), BEFORE, null, BEFORE);
            assertThat(other.state(NAME)).isEqualTo(expected[1]);
            assertThat(other.badge(NAME)).isFalse();
        }
    }

    @Test
    void theFirstReadyStatusRecordsTheNameOfTheMoment() {
        named(NAME);

        verifications.apply(shopId, IdentityStatus.READY, NOW);

        assertThat(writes("insert into shop.identity_verifications"))
                .singleElement()
                .satisfies(values -> assertThat(values)
                        .containsExactly(
                                shopId,
                                "READY",
                                IdentityVerifications.hash(NAME),
                                Timestamp.from(NOW),
                                Timestamp.from(NOW)));
        assertThat(writes("insert into shop.identity_verification_log")).hasSize(1);
        assertThat(events).containsExactly(new ShopChanged(shopId));
    }

    @Test
    void aLaterReadyStatusKeepsTheVerifiedName() {
        named("Autre Nom");
        stored = new Verification(IdentityStatus.SUSPENDED, IdentityVerifications.hash(NAME), BEFORE, null, BEFORE);

        verifications.apply(shopId, IdentityStatus.READY, NOW);

        assertThat(writes("insert into shop.identity_verifications"))
                .singleElement()
                .satisfies(values ->
                        assertThat(values).contains(IdentityVerifications.hash(NAME), Timestamp.from(BEFORE)));
    }

    @Test
    void aClosedAccountForgetsTheName() {
        stored = ready(NAME, null);

        verifications.apply(shopId, IdentityStatus.NONE, NOW);

        assertThat(writes("insert into shop.identity_verifications"))
                .singleElement()
                .satisfies(
                        values -> assertThat(values).containsExactly(shopId, "NONE", null, null, Timestamp.from(NOW)));
    }

    @Test
    void anOlderMessageOrAnErasedShopChangesNothing() {
        stored = ready(NAME, null);
        verifications.apply(shopId, IdentityStatus.SUSPENDED, BEFORE);

        shop.close(BEFORE);
        shop.purge(NOW);
        stored = null;
        verifications.apply(shopId, IdentityStatus.READY, NOW);

        UUID unknown = UUID.randomUUID();
        verifications.apply(unknown, IdentityStatus.READY, NOW);

        assertThat(writes("insert into")).isEmpty();
        assertThat(events).isEmpty();
    }

    @Test
    void aNameEnteredAfterTheVerificationWaitsForTheTeam() {
        verifications.apply(shopId, IdentityStatus.READY, NOW);
        assertThat(writes("insert into shop.identity_verifications"))
                .singleElement()
                .satisfies(values -> assertThat(values)
                        .containsExactly(shopId, "READY", null, Timestamp.from(NOW), Timestamp.from(NOW)));

        named(NAME);
        stored = ready(null, null);
        assertThat(verifications.view(shopId).state()).isEqualTo(VerificationState.NAME_TO_REVIEW);
        assertThat(verifications.hasBadge(shopId, NAME)).isFalse();

        // Un statut suivant ne l'adopte pas non plus.
        verifications.apply(shopId, IdentityStatus.READY, NOW.plusSeconds(60));
        assertThat(writes("insert into shop.identity_verifications").getLast())
                .containsExactly(shopId, "READY", null, Timestamp.from(BEFORE), Timestamp.from(NOW.plusSeconds(60)));

        decide(VerificationDecision.CONFIRM_NAME, NAME);
        assertThat(writes("update shop.identity_verifications"))
                .containsExactly(List.of(IdentityVerifications.hash(NAME), shopId));
    }

    @Test
    void theOwnerAndTheStorefrontReadTheSameState() {
        named(NAME);
        assertThat(verifications.view(shopId).state()).isEqualTo(VerificationState.NOT_VERIFIED);
        assertThat(verifications.hasBadge(shopId, NAME)).isFalse();

        stored = ready(NAME, null);
        var shown = ShopContext.run(shopId, () -> new VerificationController(verifications).verification(shopId));
        assertThat(shown.state()).isEqualTo(VerificationState.VERIFIED);
        assertThat(verifications.view(shopId).identityVerified()).isTrue();
        assertThat(verifications.hasBadge(shopId, NAME)).isTrue();
    }

    private AdminVerificationController admin() {
        return new AdminVerificationController(verifications);
    }

    private Jwt jwt() {
        return Jwt.withTokenValue("t")
                .header("alg", "none")
                .subject(actor.toString())
                .build();
    }

    private void decide(VerificationDecision decision, String examinedName) {
        admin().decideVerification(shopId, new DecisionRequest(decision, "Pièces concordantes", examinedName), jwt());
    }

    private void refused(Runnable call, Reason reason) {
        assertThatThrownBy(call::run)
                .isInstanceOfSatisfying(
                        ShopRejectedException.class, e -> assertThat(e.reason()).isEqualTo(reason));
    }

    @Test
    void theTeamConfirmsTheNameItExamined() {
        named("Nouveau Nom");
        stored = ready(NAME, null);

        refused(() -> decide(VerificationDecision.CONFIRM_NAME, NAME), Reason.VERIFICATION_NOT_ALLOWED);
        refused(() -> decide(VerificationDecision.CONFIRM_NAME, null), Reason.VERIFICATION_NOT_ALLOWED);
        decide(VerificationDecision.CONFIRM_NAME, "Nouveau Nom");

        assertThat(writes("update shop.identity_verifications"))
                .containsExactly(List.of(IdentityVerifications.hash("Nouveau Nom"), shopId));
        assertThat(writes("insert into shop.identity_verification_log"))
                .singleElement()
                .satisfies(values -> assertThat(values).contains("NAME_CONFIRMED", "Pièces concordantes", actor));
    }

    @Test
    void theTeamWithdrawsTheBadgeOnce() {
        named(NAME);
        stored = ready(NAME, null);

        decide(VerificationDecision.WITHDRAW, null);
        assertThat(writes("update shop.identity_verifications")).containsExactly(List.of(Timestamp.from(NOW), shopId));

        stored = ready(NAME, NOW);
        refused(() -> decide(VerificationDecision.WITHDRAW, null), Reason.VERIFICATION_NOT_ALLOWED);
        decide(VerificationDecision.CONFIRM_NAME, NAME);
    }

    @Test
    void aDecisionNeedsAReasonAVerificationAndAKnownShop() {
        named(NAME);
        refused(
                () -> admin().decideVerification(
                                shopId, new DecisionRequest(VerificationDecision.WITHDRAW, "a", null), jwt()),
                Reason.INVALID_MODERATION_REASON);
        refused(
                () -> admin().decideVerification(
                                shopId, new DecisionRequest(VerificationDecision.WITHDRAW, null, null), jwt()),
                Reason.INVALID_MODERATION_REASON);
        refused(
                () -> admin().decideVerification(shopId, new DecisionRequest(null, "Motif", null), jwt()),
                Reason.INVALID_FILTER);
        refused(() -> decide(VerificationDecision.WITHDRAW, null), Reason.VERIFICATION_NOT_ALLOWED);
        stored = ready(NAME, null);
        refused(() -> decide(VerificationDecision.CONFIRM_NAME, NAME), Reason.VERIFICATION_NOT_ALLOWED);
        assertThatThrownBy(() ->
                        verifications.decide(UUID.randomUUID(), VerificationDecision.WITHDRAW, "Motif", null, actor))
                .isInstanceOf(ShopSettings.ShopNotFoundException.class);

        assertThat(new ShopErrors()
                        .rejected(new ShopRejectedException(Reason.VERIFICATION_NOT_ALLOWED))
                        .getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    @SuppressWarnings("unchecked")
    void theListComputesAndFiltersTheState() throws SQLException {
        ResultSet row = mock(ResultSet.class);
        when(row.getObject("id", UUID.class)).thenReturn(shopId);
        when(row.getString("slug")).thenReturn("chez-awa");
        when(row.getString("name")).thenReturn("Chez Awa");
        when(row.getString("country")).thenReturn("CI");
        when(row.getString("seller_name")).thenReturn("Nouveau Nom");
        when(row.getString("status")).thenReturn("READY");
        when(row.getString("seller_name_hash")).thenReturn(IdentityVerifications.hash(NAME));
        when(row.getTimestamp("verified_at")).thenReturn(Timestamp.from(BEFORE));
        when(row.getTimestamp("changed_at")).thenReturn(Timestamp.from(BEFORE));
        when(jdbc.query(eq(IdentityVerifications.LIST), any(RowMapper.class)))
                .thenAnswer(call -> List.of(((RowMapper<?>) call.getArgument(1)).mapRow(row, 0)));

        var page = admin().listVerifications(null, 500, -1).getBody();
        assertThat(page.total()).isEqualTo(1);
        assertThat(page.limit()).isEqualTo(AdminVerificationController.MAX_PAGE);
        assertThat(page.items()).singleElement().satisfies(entry -> {
            assertThat(entry.state()).isEqualTo(VerificationState.NAME_TO_REVIEW);
            assertThat(entry.sellerName()).isEqualTo("Nouveau Nom");
        });
        assertThat(admin().listVerifications(VerificationState.VERIFIED, 50, 0)
                        .getBody()
                        .items())
                .isEmpty();

        when(row.getString("seller_name")).thenReturn(NAME);
        assertThat(admin().listVerifications(VerificationState.VERIFIED, 50, 0)
                        .getBody()
                        .items())
                .singleElement()
                .satisfies(entry -> assertThat(entry.sellerName()).isNull());
    }
}
