package ci.butiki.commerce.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ci.butiki.commerce.catalog.ProductRequest.VariantRequest;
import java.util.Currency;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ProductTest {

    static final Currency XOF = Currency.getInstance("XOF");

    private final UUID shopId = UUID.randomUUID();

    static ProductRequest request(String name, Long price) {
        return new ProductRequest(name, null, price, null, null, null, null, null, 3, null, null, null, null);
    }

    @Test
    void newProductIsADraftInFcfa() {
        Product product = Product.create(shopId, request("  Robe en wax ", 15_000L), XOF);

        assertThat(product.getShopId()).isEqualTo(shopId);
        assertThat(product.getId()).isNotNull();
        assertThat(product.getName()).isEqualTo("Robe en wax");
        assertThat(product.getStatus()).isEqualTo(ProductStatus.DRAFT);
        assertThat(product.getCurrency()).isEqualTo("XOF");
        assertThat(product.getStockQuantity()).isEqualTo(3);
        assertThat(product.isLowStock()).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"GNF", "GMD"})
    void takesTheCurrencyOfTheShopAndIgnoresTheOneSent(String code) {
        var content = new ProductRequest(
                "Robe en wax", null, 15_000L, null, "XOF", null, null, null, null, null, null, null, null);

        Product product = Product.create(shopId, content, Currency.getInstance(code));

        assertThat(product.getCurrency()).isEqualTo(code);
        assertThat(product.getPriceAmount()).isEqualTo(15_000L);
    }

    @Test
    void stockOfAProductWithVariantsIsTheirSum() {
        UUID kept = UUID.randomUUID();
        var content = new ProductRequest(
                "Robe en wax",
                "  Coupe droite  ",
                15_000L,
                18_000L,
                "XOF",
                ProductStatus.ACTIVE,
                null,
                Map.of("Matière", "Wax"),
                99,
                5,
                List.of(
                        new VariantRequest(kept, Map.of("Taille", "M"), " RW-M ", null, 2),
                        new VariantRequest(null, Map.of("Taille", "L"), "", 16_000L, 1)),
                null,
                null);

        Product product = Product.create(shopId, content, XOF);

        assertThat(product.getStockQuantity())
                .as("99 ignoré : somme des variantes")
                .isEqualTo(3);
        assertThat(product.isLowStock()).isTrue();
        assertThat(product.getDescription()).isEqualTo("Coupe droite");
        assertThat(product.getVariants()).hasSize(2);
        assertThat(product.getVariants().get(0).getId()).isEqualTo(kept);
        assertThat(product.getVariants().get(0).getSku()).isEqualTo("RW-M");
        assertThat(product.getVariants().get(1).getId()).isNotNull();
        assertThat(product.getVariants().get(1).getSku()).isNull();
        assertThat(product.getVariants().get(1).getPriceAmount()).isEqualTo(16_000L);
        assertThat(product.getAttributes()).containsEntry("Matière", "Wax");

        product.archive();
        assertThat(product.getStatus()).isEqualTo(ProductStatus.ARCHIVED);
    }

    @Test
    void refusesInvalidContentAndSaysWhichFields() {
        var content = new ProductRequest(
                "R",
                "x".repeat(5001),
                0L,
                0L,
                "fcfa",
                null,
                null,
                Map.of("", "Wax"),
                -1,
                -1,
                List.of(new VariantRequest(null, Map.of(), null, null, null)),
                null,
                null);

        assertThatThrownBy(() -> Product.create(shopId, content, XOF))
                .isInstanceOfSatisfying(CatalogRejectedException.class, e -> {
                    assertThat(e.reason()).isEqualTo(CatalogRejectedException.Reason.INVALID_PRODUCT);
                    assertThat(e.fields())
                            .containsExactly(
                                    "name",
                                    "description",
                                    "priceAmount",
                                    "compareAtAmount",
                                    "attributes",
                                    "stockQuantity",
                                    "lowStockThreshold",
                                    "variants");
                });
    }

    @Test
    void compareAtPriceMustBeAboveThePrice() {
        var content = new ProductRequest(
                "Robe en wax", null, 15_000L, 15_000L, null, null, null, null, null, null, null, null, null);

        assertThat(content.invalidFields()).containsExactly("compareAtAmount");
        assertThat(request(null, 1L).invalidFields()).containsExactly("name");
    }

    @Test
    void imagesKeepTheirOrderAndMustBeSafeAddresses() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        var images = List.of(
                new ProductImage(first, "https://img.butiki.ci/a/1600.webp", "https://img.butiki.ci/a/320.webp 320w"),
                new ProductImage(second, "https://img.butiki.ci/b/1600.webp", null));

        Product product = Product.create(UUID.randomUUID(), withImages(images), XOF);

        assertThat(product.getImages()).extracting(ProductImage::mediaId).containsExactly(first, second);
        assertThat(withImages(List.of(new ProductImage(first, "javascript:alert(1)", null)))
                        .invalidFields())
                .containsExactly("images");
        assertThat(withImages(List.of(images.getFirst(), images.getFirst())).invalidFields())
                .containsExactly("images");
    }

    private static ProductRequest withImages(List<ProductImage> images) {
        return new ProductRequest(
                "Robe en wax", null, 15_000L, null, null, null, null, null, null, null, null, images, null);
    }

    @Test
    void aRemovedProductLeavesTheShopAndCannotBeSoldAgain() {
        var onSale = new ProductRequest(
                "Sac", null, 100L, null, null, ProductStatus.ACTIVE, null, null, null, null, null, null, null);
        Product product = Product.create(shopId, onSale, XOF);

        product.remove("Contrefaçon", java.time.Instant.EPOCH);

        assertThat(product.getStatus()).isEqualTo(ProductStatus.DRAFT);
        assertThat(product.getModerationStatus()).isEqualTo(ProductModerationStatus.REMOVED);
        assertThat(product.getModerationReason()).isEqualTo("Contrefaçon");
        assertThatThrownBy(() -> product.apply(onSale, XOF))
                .isInstanceOfSatisfying(
                        CatalogRejectedException.class,
                        e -> assertThat(e.reason()).isEqualTo(CatalogRejectedException.Reason.PRODUCT_REMOVED));
        product.apply(request("Sac", 200L), XOF);

        product.restore(java.time.Instant.EPOCH);

        assertThat(product.getStatus()).isEqualTo(ProductStatus.DRAFT);
        assertThat(product.getModerationReason()).isNull();
        product.apply(onSale, XOF);
        assertThat(product.getStatus()).isEqualTo(ProductStatus.ACTIVE);
    }
}
