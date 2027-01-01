package ci.butiki.commerce.shop;

import ci.butiki.commerce.shop.ShopRejectedException.Reason;
import ci.butiki.commerce.tenancy.AdTargets;
import ci.butiki.commerce.tenancy.MediaImages;
import ci.butiki.commerce.tenancy.ShopContext;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Publicités de la boutique courante. Chaque écriture verrouille la boutique et publie {@link ShopChanged}, qui fait
 * régénérer les pages de la vitrine.
 */
@Service
class ShopAds {

    static final Map<AdKind, Integer> LIMITS = Map.of(AdKind.SLIDE, 5, AdKind.TILE, 4);
    static final int TICKER_MAX = 5;
    static final int MESSAGE_MAX = 70;
    private static final Duration FLASH_SALE_MAX = Duration.ofDays(366);

    private final ShopRepository shops;
    private final ShopAdRepository ads;
    private final ShopAdSettingsRepository settings;
    private final MediaImages images;
    private final AdTargets targets;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    ShopAds(
            ShopRepository shops,
            ShopAdRepository ads,
            ShopAdSettingsRepository settings,
            MediaImages images,
            AdTargets targets,
            ApplicationEventPublisher events,
            Clock clock) {
        this.shops = shops;
        this.ads = ads;
        this.settings = settings;
        this.images = images;
        this.targets = targets;
        this.events = events;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    AdsResponse list() {
        UUID shopId = ShopContext.require();
        LocalDate today = today(shop(shopId));
        var current = settings.findById(shopId).orElseGet(() -> new ShopAdSettings(shopId));
        return new AdsResponse(
                ads.findAllByOrderByKindAscPositionAsc().stream()
                        .map(ad -> AdResponse.of(ad, today))
                        .toList(),
                current.getTicker(),
                current.getFlashSaleEndsAt());
    }

    @Transactional
    AdResponse create(AdRequest request) {
        Shop shop = openShop();
        if (request.kind() == null) {
            throw ShopRejectedException.invalidAd(List.of("kind"));
        }
        AdRequest normalized = request.normalized(request.kind());
        MediaImages.Image image = check(normalized);
        List<ShopAd> same = ofKind(normalized.kind());
        if (same.size() >= LIMITS.get(normalized.kind())) {
            throw new ShopRejectedException(Reason.AD_LIMIT);
        }
        int position = same.stream().mapToInt(ShopAd::getPosition).max().orElse(-1) + 1;
        var ad = new ShopAd(shop.getId(), normalized.kind(), position);
        ad.change(normalized, image);
        ShopAd saved = ads.saveAndFlush(ad);
        changed(shop);
        return AdResponse.of(saved, today(shop));
    }

    /** @param expectedVersion version lue par le commerçant ({@code If-Match}) */
    @Transactional
    AdResponse update(UUID adId, AdRequest request, Long expectedVersion) {
        Shop shop = openShop();
        ShopAd ad = find(shop.getId(), adId);
        if (expectedVersion == null) {
            throw ShopRejectedException.invalidAd(List.of("If-Match"));
        }
        if (expectedVersion != ad.getVersion()) {
            throw new ShopRejectedException(Reason.AD_CONFLICT);
        }
        AdRequest normalized = request.normalized(ad.getKind());
        ad.change(normalized, check(normalized));
        ShopAd saved = ads.saveAndFlush(ad);
        changed(shop);
        return AdResponse.of(saved, today(shop));
    }

    @Transactional
    void delete(UUID adId) {
        Shop shop = openShop();
        ads.delete(find(shop.getId(), adId));
        changed(shop);
    }

    @Transactional
    AdsResponse reorder(AdOrderRequest request) {
        Shop shop = openShop();
        if (request.kind() == null || request.ids() == null) {
            throw ShopRejectedException.invalidAd(List.of(request.kind() == null ? "kind" : "ids"));
        }
        Map<UUID, ShopAd> current =
                ofKind(request.kind()).stream().collect(Collectors.toMap(ShopAd::getId, Function.identity()));
        // La liste doit nommer chaque publicité une fois : sinon elle date d'avant un ajout ou un retrait.
        if (request.ids().size() != current.size() || !new HashSet<>(request.ids()).equals(current.keySet())) {
            throw new ShopRejectedException(Reason.AD_CONFLICT);
        }
        for (int i = 0; i < request.ids().size(); i++) {
            current.get(request.ids().get(i)).moveTo(i);
        }
        ads.saveAllAndFlush(current.values());
        changed(shop);
        return list();
    }

    @Transactional
    AdsResponse changeSettings(AdSettingsRequest request) {
        Shop shop = openShop();
        var ticker = new ArrayList<String>();
        var invalid = new ArrayList<String>();
        for (String message : request.ticker() == null ? List.<String>of() : request.ticker()) {
            String text = message == null ? "" : message.strip();
            if (text.length() > MESSAGE_MAX) {
                invalid.add("ticker");
                break;
            }
            if (!text.isEmpty()) {
                ticker.add(text);
            }
        }
        if (ticker.size() > TICKER_MAX) {
            invalid.add("ticker");
        }
        Instant endsAt = request.flashSaleEndsAt();
        Instant now = clock.instant();
        if (endsAt != null && (!endsAt.isAfter(now) || endsAt.isAfter(now.plus(FLASH_SALE_MAX)))) {
            invalid.add("flashSaleEndsAt");
        }
        if (!invalid.isEmpty()) {
            throw ShopRejectedException.invalidAd(invalid);
        }
        var current = settings.findById(shop.getId()).orElseGet(() -> new ShopAdSettings(shop.getId()));
        current.change(ticker, endsAt);
        settings.saveAndFlush(current);
        changed(shop);
        return list();
    }

    /** Ce que la vitrine affiche maintenant. */
    @Transactional(readOnly = true)
    PublicAdsResponse published() {
        UUID shopId = ShopContext.require();
        Shop shop = shop(shopId);
        LocalDate today = today(shop);
        List<ShopAd> shown = ads.findAllByOrderByKindAscPositionAsc().stream()
                .filter(ad -> ad.isActive() && !ad.isExpired(today))
                .toList();
        var current = settings.findById(shopId).orElseGet(() -> new ShopAdSettings(shopId));
        Instant flash = current.getFlashSaleEndsAt();
        return new PublicAdsResponse(
                shown.stream()
                        .filter(ad -> ad.getKind() == AdKind.SLIDE)
                        .map(this::publicAd)
                        .toList(),
                shown.stream()
                        .filter(ad -> ad.getKind() == AdKind.TILE)
                        .map(this::publicAd)
                        .toList(),
                current.getTicker(),
                flash != null && flash.isAfter(clock.instant()) ? flash : null,
                shop.getCountry().timeZone().getId());
    }

    private PublicAd publicAd(ShopAd ad) {
        boolean reachable = switch (ad.getTargetType()) {
            case COLLECTION, SALES -> true;
            case CATEGORY -> targets.hasCategory(ad.getTargetId());
            case PRODUCT -> targets.isOnSale(ad.getTargetId());
        };
        return new PublicAd(
                ad.getId(),
                ad.getImageUrl(),
                ad.getImageSrcset(),
                ad.getTitle(),
                ad.getBody(),
                ad.getCta(),
                ad.getTone(),
                ad.getTerms(),
                reachable ? ad.getTargetType() : AdTargetType.COLLECTION,
                reachable ? ad.getTargetId() : null,
                ad.getEndsOn());
    }

    /** Vérifie les champs, puis que l'image et la cible sont bien à la boutique. */
    private MediaImages.Image check(AdRequest request) {
        List<String> invalid = request.invalidFields();
        var image = request.mediaId() == null
                ? null
                : images.ready(request.mediaId()).orElse(null);
        if (request.mediaId() != null && image == null) {
            invalid.add("mediaId");
        }
        if (request.targetId() != null) {
            boolean known = request.targetType() == AdTargetType.CATEGORY
                    ? targets.hasCategory(request.targetId())
                    : targets.hasProduct(request.targetId());
            if (!known) {
                invalid.add("targetId");
            }
        }
        if (!invalid.isEmpty()) {
            throw ShopRejectedException.invalidAd(invalid);
        }
        return image;
    }

    private List<ShopAd> ofKind(AdKind kind) {
        return ads.findAllByOrderByKindAscPositionAsc().stream()
                .filter(ad -> ad.getKind() == kind)
                .toList();
    }

    private ShopAd find(UUID shopId, UUID adId) {
        return ads.findById(new ShopAd.Key(shopId, adId))
                .orElseThrow(() -> new ShopRejectedException(Reason.AD_NOT_FOUND));
    }

    /** La boutique courante, verrouillée ; refusée si elle est fermée. */
    private Shop openShop() {
        UUID shopId = ShopContext.require();
        ads.lockShop(shopId);
        Shop shop = shop(shopId);
        if (shop.getStatus() == ShopStatus.CLOSED) {
            throw new ShopRejectedException(Reason.CLOSED);
        }
        return shop;
    }

    private Shop shop(UUID shopId) {
        return shops.findById(shopId).orElseThrow(ShopSettings.ShopNotFoundException::new);
    }

    private LocalDate today(Shop shop) {
        return LocalDate.now(clock.withZone(shop.getCountry().timeZone()));
    }

    private void changed(Shop shop) {
        events.publishEvent(new ShopChanged(shop.getId()));
    }
}
