package ci.butiki.commerce.shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ci.butiki.commerce.shop.AdminShopViews.ModerationRequest;
import ci.butiki.commerce.shop.AdminShopViews.ShopDetail;
import ci.butiki.commerce.shop.AdminShopViews.ShopPage;
import ci.butiki.commerce.shop.ShopRejectedException.Reason;
import ci.butiki.commerce.tenancy.Country;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

/** Modération d'une boutique : règles du modèle, service et contrôleur, sans base ni serveur. */
class ShopModerationUnitTest {

    private static final Instant NOW = Instant.parse("2026-12-22T10:00:00Z");

    private final UUID shopId = UUID.randomUUID();
    private final UUID actor = UUID.randomUUID();
    private final Shop shop = new Shop(
            shopId, "chez-awa", "Chez Awa", ShopCategory.FOOD, ShopTemplate.GROCERY, Country.CI, UUID.randomUUID());

    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final TransactionTemplate transactions = mock(TransactionTemplate.class);
    private final ShopRepository shops = mock(ShopRepository.class);
    private final List<Object> events = new ArrayList<>();
    private final ShopModeration moderation = new ShopModeration(
            jdbc, transactions, shops, events::add, Clock.fixed(NOW, ZoneOffset.UTC), new ShopOutbox(jdbc));

    @SuppressWarnings("unchecked")
    private void runTransactions() {
        when(transactions.execute(any()))
                .thenAnswer(call -> ((TransactionCallback<Object>) call.getArgument(0)).doInTransaction(null));
    }

    @Test
    void aNewShopIsActiveAndEveryActionIsChecked() {
        assertThat(shop.getModerationStatus()).isEqualTo(ModerationStatus.ACTIVE);
        assertThat(shop.isModerated()).isFalse();

        shop.moderate(ModerationAction.SUSPEND, "  Produits interdits  ", actor, NOW);
        assertThat(shop.getModerationStatus()).isEqualTo(ModerationStatus.SUSPENDED);
        assertThat(shop.getModerationReason()).contains("Produits interdits");
        assertThat(shop.getModeratedBy()).contains(actor);
        assertThat(shop.getModeratedAt()).contains(NOW);

        assertThatThrownBy(() -> shop.moderate(ModerationAction.SUSPEND, "Encore", actor, NOW))
                .isInstanceOfSatisfying(
                        ShopRejectedException.class,
                        e -> assertThat(e.reason()).isEqualTo(Reason.MODERATION_NOT_ALLOWED));
        shop.moderate(ModerationAction.BAN, "Récidive", actor, NOW);
        assertThat(shop.getModerationStatus()).isEqualTo(ModerationStatus.BANNED);
        shop.moderate(ModerationAction.REACTIVATE, "Appel accepté", actor, NOW);
        assertThat(shop.getModerationStatus()).isEqualTo(ModerationStatus.ACTIVE);
        assertThatThrownBy(() -> shop.moderate(ModerationAction.REACTIVATE, "Rien à lever", actor, NOW))
                .isInstanceOf(ShopRejectedException.class);
    }

    @Test
    void theReasonIsRequired() {
        for (String reason : new String[] {null, "", "  ", "ab", "x".repeat(501)}) {
            assertThatThrownBy(() -> shop.moderate(ModerationAction.SUSPEND, reason, actor, NOW))
                    .isInstanceOfSatisfying(
                            ShopRejectedException.class,
                            e -> assertThat(e.reason()).isEqualTo(Reason.INVALID_MODERATION_REASON));
        }
        assertThat(shop.getModerationStatus()).isEqualTo(ModerationStatus.ACTIVE);
    }

    @Test
    void aModeratedShopCannotBePublished() {
        shop.moderate(ModerationAction.SUSPEND, "Signalements", actor, NOW);

        assertThatThrownBy(() -> shop.publish(NOW))
                .isInstanceOfSatisfying(
                        ShopRejectedException.class, e -> assertThat(e.reason()).isEqualTo(Reason.NOT_PUBLISHABLE));
    }

    @Test
    void theStorefrontHidesAModeratedShopWithoutSayingWhy() {
        ShopResponse active = ShopResponse.of(shop);
        assertThat(PublicShopResponse.of(active, null, false, null).status()).isEqualTo(ShopStatus.DRAFT);

        shop.moderate(ModerationAction.BAN, "Fraude", actor, NOW);
        ShopResponse banned = ShopResponse.of(shop);
        PublicShopResponse view = PublicShopResponse.of(banned, "Awa", true, null);
        assertThat(view.identityVerified()).isFalse();
        assertThat(view.status()).isEqualTo(ShopStatus.SUSPENDED);
        assertThat(view.published()).isFalse();
        assertThat(banned.moderation()).isEqualTo(ModerationStatus.BANNED);
    }

    @Test
    void aCachedShopWithoutModerationCountsAsActive() {
        ShopResponse old = new ShopResponse(
                shopId,
                "a",
                "A",
                null,
                null,
                "CI",
                "XOF",
                "fr",
                null,
                ShopStatus.PUBLISHED,
                false,
                null,
                true,
                NOW,
                NOW);

        assertThat(old.moderationOrActive()).isEqualTo(ModerationStatus.ACTIVE);
        assertThat(PublicShopResponse.of(old, null, false, null).published()).isTrue();
    }

    @Test
    void moderatingWritesTheLogTheOutboxAndClearsTheCache() {
        runTransactions();
        when(shops.findById(shopId)).thenReturn(Optional.of(shop));
        when(shops.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));

        ShopDetail detail = moderation.moderate(shopId, ModerationAction.SUSPEND, "Produits interdits", actor);

        assertThat(detail.summary().moderation()).isEqualTo(ModerationStatus.SUSPENDED);
        assertThat(detail.moderationReason()).isEqualTo("Produits interdits");
        assertThat(events).containsExactly(new ShopChanged(shopId));
        ArgumentCaptor<Object[]> args = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc, org.mockito.Mockito.times(2)).update(anyString(), args.capture());
        // Le motif n'est écrit que dans le journal, jamais dans l'événement.
        Object[] event = args.getAllValues().get(1);
        assertThat(java.util.Arrays.asList(event)).doesNotContain("Produits interdits");
        assertThat(String.valueOf(java.util.Arrays.asList(event)))
                .contains("commerce.shop.moderated")
                .contains("chez-awa");
    }

    @Test
    void theRecordShowsTheContactsOnlyWhileTheShopIsOnline() {
        runTransactions();
        when(shops.findById(shopId)).thenReturn(Optional.of(shop));
        shop.changeLegal(new SellerLegalInfo(
                "Awa Koné", "Cocody, Abidjan", "awa@example.com", "+2250712345678", null, null, null, true));

        assertThat(moderation.detail(shopId).orElseThrow().contacts()).isNull();

        shop.publish(NOW);
        assertThat(moderation.detail(shopId).orElseThrow().contacts())
                .isEqualTo(new AdminShopViews.ShopContacts(
                        "Awa Koné", "Cocody, Abidjan", "awa@example.com", "+2250712345678"));
    }

    @Test
    void anUnknownShopIsNotFoundAndAConcurrentChangeIsAConflict() {
        runTransactions();
        when(shops.findById(shopId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> moderation.moderate(shopId, ModerationAction.SUSPEND, "Signalements", actor))
                .isInstanceOf(ShopSettings.ShopNotFoundException.class);

        when(shops.findById(shopId)).thenReturn(Optional.of(shop));
        when(shops.saveAndFlush(any())).thenThrow(new OptimisticLockingFailureException("version"));
        assertThatThrownBy(() -> moderation.moderate(shopId, ModerationAction.SUSPEND, "Signalements", actor))
                .isInstanceOfSatisfying(
                        ShopRejectedException.class,
                        e -> assertThat(e.reason()).isEqualTo(Reason.MODERATION_NOT_ALLOWED));
    }

    @Test
    @SuppressWarnings("unchecked")
    void theListAsksForReadOnlyAccessAndEscapesTheSearch() {
        runTransactions();
        when(jdbc.queryForObject(anyString(), eq(Long.class), any(Object[].class)))
                .thenReturn(3L);
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class))).thenReturn(List.of());

        ShopPage page = moderation.list(
                new ShopModeration.Filters("50%_off", ModerationStatus.SUSPENDED, ShopStatus.PUBLISHED, "CI"), 20, 40);

        assertThat(page.total()).isEqualTo(3);
        assertThat(page.limit()).isEqualTo(20);
        assertThat(page.offset()).isEqualTo(40);
        verify(jdbc).queryForObject("select set_config('app.platform_read', 'on', true)", String.class);
        ArgumentCaptor<Object[]> args = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).queryForObject(anyString(), eq(Long.class), args.capture());
        assertThat(args.getValue()).contains("SUSPENDED", "PUBLISHED", "CI", "%50\\%\\_off%");
    }

    @Test
    void likeWildcardsAreEscaped() {
        assertThat(ShopModeration.escapeLike("a%b_c\\d")).isEqualTo("a\\%b\\_c\\\\d");
    }

    @Test
    void theControllerChecksFiltersAndTheAction() {
        ShopModeration service = mock(ShopModeration.class);
        AdminShopController controller = new AdminShopController(service, null);
        when(service.list(any(), anyInt(), anyInt())).thenReturn(new ShopPage(List.of(), 0, 50, 0));

        assertThat(controller.list(null, null, null, "CI", 500, -3).getStatusCode())
                .isEqualTo(HttpStatus.OK);
        verify(service).list(any(), eq(AdminShopController.MAX_PAGE), eq(0));
        assertThatThrownBy(() -> controller.list(null, null, null, "ci", 50, 0))
                .isInstanceOf(ShopRejectedException.class);
        assertThatThrownBy(() -> controller.list("x".repeat(61), null, null, null, 50, 0))
                .isInstanceOf(ShopRejectedException.class);

        Jwt jwt = Jwt.withTokenValue("t")
                .header("alg", "none")
                .subject(actor.toString())
                .build();
        assertThatThrownBy(() -> controller.moderate(shopId, new ModerationRequest(null, "Motif"), jwt))
                .isInstanceOf(ShopRejectedException.class);
        assertThatThrownBy(() -> controller.get(shopId)).isInstanceOf(ShopSettings.ShopNotFoundException.class);
    }

    @Test
    void errorCodesAreStable() {
        var errors = new ShopErrors();
        assertThat(errors.rejected(new ShopRejectedException(Reason.INVALID_MODERATION_REASON))
                        .getBody()
                        .getProperties())
                .containsEntry("code", "shop.moderation-reason-invalid");
        assertThat(errors.rejected(new ShopRejectedException(Reason.MODERATION_NOT_ALLOWED))
                        .getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);
        assertThat(errors.rejected(new ShopRejectedException(Reason.INVALID_FILTER))
                        .getBody()
                        .getProperties())
                .containsEntry("code", "shop.invalid-filter");
    }
}
