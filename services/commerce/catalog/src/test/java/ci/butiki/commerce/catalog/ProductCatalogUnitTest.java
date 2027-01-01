package ci.butiki.commerce.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ci.butiki.commerce.catalog.CatalogRejectedException.Reason;
import ci.butiki.commerce.tenancy.CatalogUsage;
import ci.butiki.commerce.tenancy.Country;
import ci.butiki.commerce.tenancy.MediaAddresses;
import ci.butiki.commerce.tenancy.PlanLimits;
import ci.butiki.commerce.tenancy.ShopContext;
import ci.butiki.commerce.tenancy.ShopCountries;
import ci.butiki.commerce.tenancy.ShopDirectory;
import ci.butiki.commerce.tenancy.UnknownShopException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

/** Règles du catalogue et réponses HTTP, sans base : CatalogTest (module app) vérifie le reste. */
class ProductCatalogUnitTest {

    private final UUID shopId = UUID.randomUUID();
    private final ProductRepository products = mock(ProductRepository.class);
    private final CategoryRepository categories = mock(CategoryRepository.class);
    private final OutboxEventRepository outbox = mock(OutboxEventRepository.class);
    private final List<Object> events = new ArrayList<>();
    private final PlanLimits limits = mock(PlanLimits.class);
    private final ProductCatalog catalog = new ProductCatalog(
            products,
            categories,
            outbox,
            new CatalogProperties(2, 5),
            limits,
            Clock.fixed(Instant.parse("2026-12-09T10:00:00Z"), ZoneOffset.UTC),
            events::add,
            new MediaAddresses("https://img.butiki.ci"));
    private final ShopCountries countries = mock(ShopCountries.class);
    private final ProductController controller = new ProductController(catalog, new ProductReads(catalog), countries);
    private final CatalogErrors errors = new CatalogErrors();

    @BeforeEach
    void saves() {
        when(countries.of(shopId)).thenReturn(Country.CI);
        when(products.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        when(categories.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
    }

    private <T> T inShop(Supplier<T> work) {
        return ShopContext.run(shopId, work);
    }

    @Test
    void createWritesTheProductAndItsEvent() {
        var response = inShop(() -> controller.createProduct(shopId, ProductTest.request("Robe en wax", 15_000L)));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(response.getBody().name()).isEqualTo("Robe en wax");
        var event = ArgumentCaptor.forClass(OutboxEvent.class);
        verify(outbox).save(event.capture());
        assertThat(event.getValue().getType()).isEqualTo("commerce.product.changed");
        assertThat(event.getValue().getPayload()).containsEntry("change", "CREATED");
    }

    @Test
    void quotaCountsDraftsAndActiveProducts() {
        when(products.countByStatusIn(anyCollection())).thenReturn(2L);

        assertThatThrownBy(() -> inShop(() -> catalog.create(ProductTest.request("Robe", 1L), ProductTest.XOF)))
                .isInstanceOfSatisfying(
                        CatalogRejectedException.class,
                        e -> assertThat(e.reason()).isEqualTo(Reason.QUOTA_REACHED));
        verify(products, never()).saveAndFlush(any());
    }

    @Test
    void thePaidPlanSetsTheCeilingInPlaceOfTheTrialOne() {
        when(limits.forShop(shopId)).thenReturn(Optional.of(new PlanLimits.Limits("ESSENTIEL", 3, null)));
        when(products.countByStatusIn(anyCollection())).thenReturn(2L);

        var response = inShop(() -> controller.createProduct(shopId, ProductTest.request("Robe", 1L)));
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);

        when(products.countByStatusIn(anyCollection())).thenReturn(3L);
        assertThatThrownBy(() -> inShop(() -> catalog.create(ProductTest.request("Pagne", 1L), ProductTest.XOF)))
                .isInstanceOfSatisfying(
                        CatalogRejectedException.class,
                        e -> assertThat(e.reason()).isEqualTo(Reason.QUOTA_REACHED));
    }

    @Test
    void usageReportsTheCountAndTheCeilingInForce() {
        when(products.countByStatusIn(anyCollection())).thenReturn(1L);

        assertThat(catalog.products(shopId)).isEqualTo(new CatalogUsage.ProductUsage(1, 2));

        when(limits.forShop(shopId)).thenReturn(Optional.of(new PlanLimits.Limits("ESSENTIEL", 200, null)));
        assertThat(catalog.products(shopId).max()).isEqualTo(200);
    }

    @Test
    void updateRefusesAStaleVersionAndUnknownCategory() {
        Product product = Product.create(shopId, ProductTest.request("Robe", 1L), ProductTest.XOF);
        when(products.findById(any())).thenReturn(Optional.of(product));
        var stale = new ProductRequest("Robe", null, 2L, null, null, null, null, null, null, null, null, null, 7L);
        var unknownCategory = new ProductRequest(
                "Robe", null, 2L, null, null, null, UUID.randomUUID(), null, null, null, null, null, null);

        assertThatThrownBy(() -> inShop(() -> catalog.update(product.getId(), stale, ProductTest.XOF)))
                .isInstanceOfSatisfying(
                        CatalogRejectedException.class,
                        e -> assertThat(e.reason()).isEqualTo(Reason.CONFLICT));
        assertThatThrownBy(() -> inShop(() -> catalog.update(product.getId(), unknownCategory, ProductTest.XOF)))
                .isInstanceOfSatisfying(
                        CatalogRejectedException.class,
                        e -> assertThat(e.fields()).containsExactly("categoryId"));

        var updated =
                inShop(() -> controller.updateProduct(shopId, product.getId(), ProductTest.request("Robe longue", 3L)));
        assertThat(updated.name()).isEqualTo("Robe longue");
        assertThat(inShop(() -> controller.getProduct(shopId, product.getId())).priceAmount())
                .isEqualTo(3L);
    }

    @Test
    void onlyTheShopMediaCanBeAddedButStoredImagesStay() {
        var stored = new ProductImage(UUID.randomUUID(), "https://ailleurs.test/robe.webp", null);
        UUID mediaId = UUID.randomUUID();
        String url = "https://img.butiki.ci/shops/" + shopId + "/media/" + mediaId + "/v1/320.webp";
        var own = new ProductImage(mediaId, url, url + " 320w");
        var hiddenInSrcset = new ProductImage(mediaId, url, url + " 320w, https://ailleurs.test/x.webp 640w");
        Product product = Product.create(shopId, withImages(stored), ProductTest.XOF);
        when(products.findById(any())).thenReturn(Optional.of(product));

        inShop(() -> catalog.update(product.getId(), withImages(stored, own), ProductTest.XOF));
        assertThat(product.getImages()).containsExactly(stored, own);

        assertThatThrownBy(() -> inShop(() -> catalog.create(withImages(stored), ProductTest.XOF)))
                .isInstanceOfSatisfying(
                        CatalogRejectedException.class,
                        e -> assertThat(e.fields()).containsExactly("images"));
        assertThatThrownBy(() ->
                        inShop(() -> catalog.update(product.getId(), withImages(hiddenInSrcset), ProductTest.XOF)))
                .isInstanceOf(CatalogRejectedException.class);
    }

    private static ProductRequest withImages(ProductImage... images) {
        return new ProductRequest(
                "Robe", null, 1L, null, null, null, null, null, null, null, null, List.of(images), null);
    }

    @Test
    void archiveIsIdempotentAndUnarchivingRespectsTheQuota() {
        Product product = Product.create(shopId, ProductTest.request("Robe", 1L), ProductTest.XOF);
        when(products.findById(any())).thenReturn(Optional.of(product));

        assertThat(inShop(() -> controller.archiveProduct(shopId, product.getId()))
                        .getStatusCode())
                .isEqualTo(HttpStatus.NO_CONTENT);
        inShop(() -> controller.archiveProduct(shopId, product.getId()));
        verify(outbox).save(any());
        assertThat(events).isNotEmpty().allMatch(e -> e instanceof ProductChanged);

        when(products.countByStatusIn(anyCollection())).thenReturn(2L);
        var active = new ProductRequest(
                "Robe", null, 1L, null, null, ProductStatus.ACTIVE, null, null, null, null, null, null, null);
        assertThatThrownBy(() -> inShop(() -> catalog.update(product.getId(), active, ProductTest.XOF)))
                .isInstanceOf(CatalogRejectedException.class);
    }

    @Test
    void searchEscapesTheQueryAndBoundsThePage() {
        when(products.findAll(any(Specification.class), any(Pageable.class)))
                .thenAnswer(call -> new PageImpl<Product>(List.of(), call.getArgument(1, Pageable.class), 0));

        var page = inShop(() -> controller.listProducts(shopId, " 50%_Wax ", null, UUID.randomUUID(), -3, 1000));

        assertThat(page.page()).isZero();
        assertThat(page.size()).isEqualTo(ProductCatalog.MAX_PAGE_SIZE);
        assertThat(page.items()).isEmpty();
    }

    @Test
    void categoriesAreUniqueByName() {
        var created = inShop(() -> controller.createCategory(shopId, new CategoryResponse.Create(" Robes ")));
        assertThat(created.getBody().name()).isEqualTo("Robes");

        when(categories.existsByNameIgnoreCase("Robes")).thenReturn(true);
        assertThatThrownBy(() -> inShop(() -> catalog.createCategory("Robes")))
                .isInstanceOfSatisfying(
                        CatalogRejectedException.class,
                        e -> assertThat(e.reason()).isEqualTo(Reason.CATEGORY_EXISTS));
        assertThatThrownBy(() -> inShop(() -> catalog.createCategory(" ")))
                .isInstanceOf(CatalogRejectedException.class);
        assertThatThrownBy(() -> inShop(() -> {
                    catalog.deleteCategory(UUID.randomUUID());
                    return null;
                }))
                .isInstanceOfSatisfying(
                        CatalogRejectedException.class,
                        e -> assertThat(e.reason()).isEqualTo(Reason.NOT_FOUND));
        when(categories.findAllByOrderByPositionAscNameAsc()).thenReturn(List.of());
        assertThat(inShop(() -> controller.listCategories(shopId))).isEmpty();
    }

    @Test
    void refusalsBecomeProblems() {
        var invalid = errors.rejected(new CatalogRejectedException(Reason.INVALID_PRODUCT, List.of("name")));
        assertThat(invalid.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(invalid.getBody().getProperties()).containsEntry("code", "product.invalid");
        assertThat(invalid.getBody().getProperties()).containsEntry("fields", List.of("name"));

        for (Reason reason : Reason.values()) {
            assertThat(errors.rejected(new CatalogRejectedException(reason))
                            .getBody()
                            .getProperties())
                    .containsKey("code");
        }
        var concurrent = errors.concurrent(new ObjectOptimisticLockingFailureException(Product.class, "id"));
        assertThat(concurrent.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void publicReadsOnlyServeAPublishedShopAndProductsOnSale() {
        var directory = new ShopDirectory() {
            @Override
            public java.util.Optional<UUID> publishedShopId(String slug) {
                return "chez-awa".equals(slug) ? java.util.Optional.of(shopId) : java.util.Optional.empty();
            }

            @Override
            public java.util.Optional<String> slugOf(UUID id) {
                return java.util.Optional.empty();
            }
        };
        var publicController = new PublicProductController(directory, catalog);
        var robe = inShop(() -> catalog.create(
                new ProductRequest(
                        "Robe en wax",
                        null,
                        15_000L,
                        null,
                        null,
                        ProductStatus.ACTIVE,
                        null,
                        java.util.Map.of("Matière", "Wax"),
                        null,
                        null,
                        List.of(new ProductRequest.VariantRequest(
                                null, java.util.Map.of("Taille", "M"), null, null, 2)),
                        null,
                        null),
                ProductTest.XOF));
        var draft = inShop(() -> catalog.create(ProductTest.request("Brouillon", 1_000L), ProductTest.XOF));
        when(products.findById(new ShopScopedId(shopId, robe.getId()))).thenReturn(java.util.Optional.of(robe));
        when(products.findById(new ShopScopedId(shopId, draft.getId()))).thenReturn(java.util.Optional.of(draft));
        when(products.searchOnSale(any(), any(), any(), any(Pageable.class)))
                .thenAnswer(call -> new PageImpl<>(List.of(robe), call.getArgument(3, Pageable.class), 1));
        when(categories.findAllByOrderByPositionAscNameAsc()).thenReturn(List.of());

        var found = publicController.publicProducts("chez-awa", "  robe, wax! ", null, 0, 24, false);
        assertThat(found.getBody().items()).extracting(PublicProduct::name).containsExactly("Robe en wax");
        assertThat(found.getHeaders().getCacheControl()).contains("max-age=60");
        verify(products).searchOnSale(eq("robe wax"), eq("robe:* & wax:*"), eq(null), any(Pageable.class));

        var detail = publicController.publicProduct("chez-awa", robe.getId()).getBody();
        assertThat(detail.product().options()).containsEntry("Taille", List.of("M"));
        assertThat(detail.variants().getFirst().priceAmount()).isEqualTo(15_000L);
        assertThat(detail.variants().getFirst().inStock()).isTrue();

        assertThat(publicController.publicProduct("chez-awa", draft.getId()).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(publicController.publicProduct("inconnue", robe.getId()).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(publicController
                        .publicProducts("inconnue", null, null, 0, 24, false)
                        .getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(publicController.publicCategories("chez-awa").getBody()).isEmpty();
        assertThat(publicController.publicCategories("inconnue").getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void promotionsAreReadInBoundedPages() {
        var page = ArgumentCaptor.forClass(Pageable.class);
        when(products.findAll(org.mockito.ArgumentMatchers.<Specification<Product>>any(), page.capture()))
                .thenReturn(new PageImpl<>(List.of()));

        assertThat(inShop(() -> catalog.promotions(-1, 500)).getContent()).isEmpty();

        assertThat(page.getValue().getPageNumber()).isZero();
        assertThat(page.getValue().getPageSize()).isLessThan(500);
    }

    @Test
    void anAdCanOnlyTargetWhatTheShopHas() {
        var targets = new CatalogAdTargets(categories, products);
        var product = inShop(() -> catalog.create(ProductTest.request("Brouillon", 1_000L), ProductTest.XOF));
        var key = new ShopScopedId(shopId, product.getId());
        when(products.findById(key)).thenReturn(Optional.of(product));
        when(products.existsById(key)).thenReturn(true);
        when(categories.existsById(key)).thenReturn(true);

        assertThat(inShop(() -> targets.hasProduct(product.getId()))).isTrue();
        assertThat(inShop(() -> targets.isOnSale(product.getId()))).isFalse();
        assertThat(inShop(() -> targets.hasCategory(product.getId()))).isTrue();
        assertThat(inShop(() -> targets.hasCategory(UUID.randomUUID()))).isFalse();
    }

    @Test
    void offersOnlyProductsOnSaleWithTheirVariantsCurrentPrices() {
        var robe = inShop(() -> catalog.create(
                new ProductRequest(
                        "Robe en wax",
                        null,
                        15_000L,
                        null,
                        null,
                        ProductStatus.ACTIVE,
                        null,
                        null,
                        null,
                        null,
                        List.of(new ProductRequest.VariantRequest(
                                null, java.util.Map.of("Taille", "L"), null, 17_000L, 2)),
                        null,
                        null),
                ProductTest.XOF));
        var draft = inShop(() -> catalog.create(ProductTest.request("Brouillon", 1_000L), ProductTest.XOF));
        when(products.findAllById(any())).thenReturn(List.of(robe, draft));
        var offers = new CatalogOffers(products);

        var found = inShop(() -> offers.offers(List.of(robe.getId(), draft.getId())));

        assertThat(found).containsOnlyKeys(robe.getId());
        var offer = found.get(robe.getId());
        assertThat(offer.stockQuantity()).isEqualTo(2);
        var variant = offer.variant(robe.getVariants().getFirst().getId()).orElseThrow();
        assertThat(variant.label()).isEqualTo("L");
        assertThat(variant.priceAmount()).isEqualTo(17_000L);
        assertThat(inShop(() -> offers.offers(List.of()))).isEmpty();
    }

    @Test
    void anUnknownShopIsNotFound() {
        var response = errors.unknownShop(new UnknownShopException(shopId));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getBody().getProperties()).containsEntry("code", "shop.not-found");
    }

    @Test
    void removalAndRestorationEachChangeTheProductOnce() {
        Product product = Product.create(shopId, ProductTest.request("Sac", 100L), ProductTest.XOF);
        when(products.findById(new ShopScopedId(shopId, product.getId()))).thenReturn(java.util.Optional.of(product));

        assertThat(inShop(() -> catalog.restore(product.getId()))).isFalse();
        inShop(() -> {
            catalog.remove(product.getId(), "Contrefaçon");
            catalog.remove(product.getId(), "Autre motif");
            return null;
        });
        assertThat(product.getModerationReason()).isEqualTo("Contrefaçon");
        assertThat(inShop(() -> catalog.restore(product.getId()))).isTrue();

        assertThat(events).hasSize(2);
        assertThat(errors.rejected(new CatalogRejectedException(Reason.PRODUCT_REMOVED))
                        .getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);
    }
}
