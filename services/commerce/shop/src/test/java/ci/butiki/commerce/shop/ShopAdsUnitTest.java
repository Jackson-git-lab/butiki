package ci.butiki.commerce.shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ci.butiki.commerce.shop.ShopRejectedException.Reason;
import ci.butiki.commerce.tenancy.AdTargets;
import ci.butiki.commerce.tenancy.Country;
import ci.butiki.commerce.tenancy.MediaImages;
import ci.butiki.commerce.tenancy.ShopContext;
import ci.butiki.commerce.tenancy.ShopDirectory;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Règles des publicités et réponses HTTP, sans base : ShopAdsTest (module app) vérifie le reste. */
class ShopAdsUnitTest {

    private static final Instant NOW = Instant.parse("2026-12-31T23:30:00Z");

    private final UUID shopId = UUID.randomUUID();
    private final UUID mediaId = UUID.randomUUID();
    private final ShopRepository shops = mock(ShopRepository.class);
    private final ShopAdRepository repository = mock(ShopAdRepository.class);
    private final ShopAdSettingsRepository settings = mock(ShopAdSettingsRepository.class);
    private final AdTargets targets = mock(AdTargets.class);
    private final MediaImages images = id -> id.equals(mediaId)
            ? Optional.of(new MediaImages.Image("https://img.test/640.webp", "https://img.test/320.webp 320w"))
            : Optional.empty();
    private final List<Object> events = new ArrayList<>();
    private final List<ShopAd> stored = new ArrayList<>();
    private final ShopAds ads =
            new ShopAds(shops, repository, settings, images, targets, events::add, Clock.fixed(NOW, ZoneOffset.UTC));
    private final ShopAdController controller = new ShopAdController(ads);
    private Shop shop = shop(Country.CI);

    @BeforeEach
    void repositories() {
        when(shops.findById(shopId)).thenAnswer(call -> Optional.of(shop));
        when(repository.findAllByOrderByKindAscPositionAsc())
                .thenAnswer(call -> stored.stream()
                        .sorted(Comparator.comparing((ShopAd a) -> a.getKind().name())
                                .thenComparingInt(ShopAd::getPosition))
                        .toList());
        when(repository.saveAndFlush(any())).thenAnswer(call -> {
            ShopAd ad = call.getArgument(0);
            if (!stored.contains(ad)) {
                stored.add(ad);
            }
            return ad;
        });
        when(repository.findById(any()))
                .thenAnswer(call -> stored.stream()
                        .filter(a -> call.getArgument(0).equals(new ShopAd.Key(shopId, a.getId())))
                        .findFirst());
    }

    private Shop shop(Country country) {
        return new Shop(
                shopId, "chez-awa", "Chez Awa", ShopCategory.FOOD, ShopTemplate.GROCERY, country, UUID.randomUUID());
    }

    private <T> T inShop(Supplier<T> work) {
        return ShopContext.run(shopId, work);
    }

    private AdRequest request(AdKind kind, String title, AdTargetType type, UUID targetId, LocalDate endsOn) {
        return new AdRequest(
                kind, mediaId, title, " ", "Voir", AdTone.DARK, "Selon stock", type, targetId, null, endsOn);
    }

    private AdRequest slide(String title) {
        return request(AdKind.SLIDE, title, AdTargetType.COLLECTION, null, null);
    }

    private void assertRefused(Supplier<?> call, Reason reason, String... fields) {
        assertThatThrownBy(() -> inShop(call)).isInstanceOfSatisfying(ShopRejectedException.class, e -> {
            assertThat(e.reason()).isEqualTo(reason);
            assertThat(e.fields()).containsExactly(fields);
        });
    }

    @Test
    void anAdIsAddedLastAndTheStorefrontIsTold() {
        var first = inShop(() -> controller.createShopAd(shopId, slide("  Soldes ")));
        var second = inShop(() -> controller.createShopAd(shopId, slide("Nouveautés")));

        assertThat(first.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(first.getHeaders().getETag()).isEqualTo("\"0\"");
        assertThat(first.getBody().title()).isEqualTo("Soldes");
        assertThat(first.getBody().body()).isNull();
        assertThat(first.getBody().imageUrl()).isEqualTo("https://img.test/640.webp");
        assertThat(first.getBody().active()).isTrue();
        assertThat(stored).extracting(ShopAd::getPosition).containsExactly(0, 1);
        assertThat(second.getBody().id()).isNotEqualTo(first.getBody().id());
        assertThat(events).containsOnly(new ShopChanged(shopId)).hasSize(2);
        verify(repository, org.mockito.Mockito.times(2)).lockShop(shopId);
    }

    @Test
    void aTileHasNoButtonTermsNorEndDate() {
        var tile = inShop(() -> ads.create(
                request(AdKind.TILE, "Rayon", AdTargetType.SALES, UUID.randomUUID(), LocalDate.parse("2027-01-31"))));

        assertThat(tile.cta()).isNull();
        assertThat(tile.terms()).isNull();
        assertThat(tile.endsOn()).isNull();
        assertThat(tile.targetId()).isNull();
    }

    @Test
    void invalidFieldsForeignImagesAndUnknownTargetsAreRefused() {
        assertRefused(
                () -> ads.create(new AdRequest(
                        AdKind.SLIDE,
                        UUID.randomUUID(),
                        "x".repeat(51),
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null)),
                Reason.INVALID_AD,
                "title",
                "tone",
                "targetType",
                "mediaId");
        assertRefused(
                () -> ads.create(request(AdKind.SLIDE, "Robe", AdTargetType.PRODUCT, UUID.randomUUID(), null)),
                Reason.INVALID_AD,
                "targetId");
        assertRefused(
                () -> ads.create(request(AdKind.SLIDE, "Robe", AdTargetType.CATEGORY, null, null)),
                Reason.INVALID_AD,
                "targetId");
        assertRefused(
                () -> ads.create(request(null, "Robe", AdTargetType.COLLECTION, null, null)),
                Reason.INVALID_AD,
                "kind");
        assertThat(stored).isEmpty();
    }

    @Test
    void thereAreAtMostFiveSlides() {
        for (int i = 0; i < 5; i++) {
            inShop(() -> ads.create(slide("Bannière")));
        }

        assertRefused(() -> ads.create(slide("De trop")), Reason.AD_LIMIT);
    }

    @Test
    void anUpdateNeedsTheVersionThatWasRead() {
        UUID id = inShop(() -> ads.create(slide("Avant"))).id();

        assertRefused(() -> ads.update(id, slide("Après"), null), Reason.INVALID_AD, "If-Match");
        assertRefused(() -> ads.update(id, slide("Après"), 7L), Reason.AD_CONFLICT);
        assertRefused(() -> ads.update(UUID.randomUUID(), slide("Après"), 0L), Reason.AD_NOT_FOUND);
        var updated = inShop(() -> controller.updateShopAd(shopId, id, "W/\"0\"", slide("Après")));
        assertThat(updated.getBody().title()).isEqualTo("Après");

        inShop(() -> controller.deleteShopAd(shopId, id));
        verify(repository).delete(stored.getFirst());
    }

    @Test
    void theNewOrderNamesEveryAdOnce() {
        UUID first = inShop(() -> ads.create(slide("Un"))).id();
        UUID second = inShop(() -> ads.create(slide("Deux"))).id();

        assertRefused(() -> ads.reorder(new AdOrderRequest(AdKind.SLIDE, List.of(first, first))), Reason.AD_CONFLICT);
        var reordered = inShop(
                () -> controller.reorderShopAds(shopId, new AdOrderRequest(AdKind.SLIDE, List.of(second, first))));

        assertThat(reordered.ads()).extracting(AdResponse::title).containsExactly("Deux", "Un");
    }

    @Test
    void theTickerAndTheFlashSaleAreBounded() {
        var saved = new ShopAdSettings(shopId);
        when(settings.findById(shopId)).thenReturn(Optional.of(saved));
        Instant end = NOW.plusSeconds(3600);

        var result = inShop(() -> controller.changeShopAdSettings(
                shopId, new AdSettingsRequest(List.of(" Ouvert le dimanche ", " "), end)));

        assertThat(result.ticker()).containsExactly("Ouvert le dimanche");
        assertThat(result.flashSaleEndsAt()).isEqualTo(end);
        assertRefused(
                () -> ads.changeSettings(new AdSettingsRequest(List.of("x".repeat(71)), NOW)),
                Reason.INVALID_AD,
                "ticker",
                "flashSaleEndsAt");
        assertRefused(
                () -> ads.changeSettings(new AdSettingsRequest(List.of("a", "b", "c", "d", "e", "f"), null)),
                Reason.INVALID_AD,
                "ticker");
    }

    @Test
    void theStorefrontSeesOnlyWhatIsShownInTheCountryTimeZone() {
        // 23 h 30 UTC : déjà le 1er janvier à Kampala, encore le 31 décembre à Abidjan.
        LocalDate lastDay = LocalDate.parse("2026-12-31");
        UUID gone = UUID.randomUUID();
        when(targets.hasCategory(gone)).thenReturn(true);
        inShop(() -> ads.create(request(AdKind.SLIDE, "Fin d'année", AdTargetType.CATEGORY, gone, lastDay)));
        inShop(() -> ads.create(new AdRequest(
                AdKind.TILE,
                mediaId,
                "Masquée",
                null,
                null,
                AdTone.LIGHT,
                null,
                AdTargetType.COLLECTION,
                null,
                false,
                null)));
        when(targets.hasCategory(gone)).thenReturn(false);

        var abidjan = inShop(ads::published);

        assertThat(abidjan.slides()).singleElement().satisfies(ad -> {
            assertThat(ad.targetType()).isEqualTo(AdTargetType.COLLECTION);
            assertThat(ad.targetId()).isNull();
            assertThat(ad.srcset()).isNotBlank();
        });
        assertThat(abidjan.tiles()).isEmpty();
        assertThat(abidjan.timeZone()).isEqualTo("Africa/Abidjan");

        shop = shop(Country.UG);
        assertThat(inShop(ads::published).slides()).isEmpty();
        assertThat(inShop(ads::list).ads())
                .first()
                .satisfies(ad -> assertThat(ad.expired()).isTrue());
    }

    @Test
    void aClosedShopKeepsItsAdsAsTheyAre() {
        shop.close(NOW);

        assertRefused(() -> ads.create(slide("Trop tard")), Reason.CLOSED);
    }

    @Test
    void theStorefrontAnswers404ForAShopThatIsNotOnline() {
        var directory = mock(ShopDirectory.class);
        when(directory.publishedShopId("chez-awa")).thenReturn(Optional.of(shopId));
        var publicController = new PublicShopAdController(directory, ads);

        assertThat(publicController.publicAds("chez-awa").getHeaders().getCacheControl())
                .contains("max-age=60");
        assertThat(publicController.publicAds("inconnue").getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void closingTheShopErasesItsAdsAndSettings() {
        var saved = new ShopAdSettings(shopId);
        when(settings.findById(shopId)).thenReturn(Optional.of(saved));
        var lifecycle = new ShopAdsLifecycle(
                repository, settings, new TransactionTemplate(mock(PlatformTransactionManager.class)));

        assertThat(lifecycle.purge(shopId)).isTrue();

        verify(repository).deleteAll(List.of());
        verify(settings).delete(saved);
    }
}
