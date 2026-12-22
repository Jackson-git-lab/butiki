package ci.butiki.commerce.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import ci.butiki.commerce.catalog.ProductRequest.VariantRequest;
import java.util.Currency;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ImportMergeTest {

    private static final Currency XOF = Currency.getInstance("XOF");

    private static ImportPlan.Product line(String description, long price, String category, Integer stock) {
        return new ImportPlan.Product("ROBE", "Robe", description, price, category, stock, List.of(), List.of(2));
    }

    private static ProductRequest existing() {
        return new ProductRequest(
                "Robe",
                "Ancienne description",
                10_000L,
                12_000L,
                "XOF",
                ProductStatus.ACTIVE,
                UUID.randomUUID(),
                Map.of("Matière", "Wax"),
                7,
                2,
                null,
                null,
                null);
    }

    @Test
    void newProductIsADraftWithoutStockByDefault() {
        var merged = ImportMerge.merge(null, line(null, 5_000, null, null), null);

        assertThat(merged.status()).isEqualTo(ProductStatus.DRAFT);
        assertThat(merged.stockQuantity()).isZero();
        assertThat(merged.description()).isNull();
        assertThat(merged.categoryId()).isNull();
        assertThat(merged.compareAtAmount()).isNull();
    }

    @Test
    void emptyCellsKeepTheExistingValues() {
        var old = existing();

        var merged = ImportMerge.merge(old, line(null, 10_000, null, null), null);

        assertThat(merged.description()).isEqualTo("Ancienne description");
        assertThat(merged.categoryId()).isEqualTo(old.categoryId());
        assertThat(merged.stockQuantity()).isEqualTo(7);
        assertThat(merged.status()).isEqualTo(ProductStatus.ACTIVE);
        assertThat(merged.attributes()).containsEntry("Matière", "Wax");
        assertThat(merged.compareAtAmount()).isEqualTo(12_000L);
    }

    @Test
    void filledCellsReplaceTheExistingValues() {
        UUID category = UUID.randomUUID();

        var merged = ImportMerge.merge(existing(), line("Neuve", 9_000, "Robes", 3), category);

        assertThat(merged.description()).isEqualTo("Neuve");
        assertThat(merged.categoryId()).isEqualTo(category);
        assertThat(merged.stockQuantity()).isEqualTo(3);
        assertThat(merged.priceAmount()).isEqualTo(9_000);
    }

    @Test
    void compareAtPriceIsDroppedWhenNotAboveTheNewPrice() {
        var merged = ImportMerge.merge(existing(), line(null, 12_000, null, null), null);

        assertThat(merged.compareAtAmount()).isNull();
    }

    @Test
    void variantsKeepIdAndSkuOfTheMatchingOptions() {
        UUID id = UUID.randomUUID();
        Map<String, String> m = Map.of("Taille", "M");
        var old = new ProductRequest(
                "T-shirt",
                null,
                6_500L,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                List.of(new VariantRequest(id, m, "TEE-M", 6_500L, 4)),
                null,
                null);
        var plan = new ImportPlan.Product(
                "TEE",
                "T-shirt",
                null,
                6_500,
                null,
                null,
                List.of(new ImportPlan.Variant(m, null, 9), new ImportPlan.Variant(Map.of("Taille", "L"), 7_000L, 2)),
                List.of(2, 3));

        var merged = ImportMerge.merge(old, plan, null);

        assertThat(merged.variants()).hasSize(2);
        assertThat(merged.variants().get(0).id()).isEqualTo(id);
        assertThat(merged.variants().get(0).sku()).isEqualTo("TEE-M");
        assertThat(merged.variants().get(0).stockQuantity()).isEqualTo(9);
        assertThat(merged.variants().get(1).id()).isNull();
        assertThat(merged.variants().get(1).priceAmount()).isEqualTo(7_000L);
    }

    @Test
    void currentRebuildsTheRequestOfAProduct() {
        var request =
                new ProductRequest(" Robe ", "Desc", 10_000L, null, null, null, null, null, 4, 1, null, null, null);
        Product product = Product.create(UUID.randomUUID(), request, XOF);

        var current = ImportMerge.current(product);

        assertThat(current.name()).isEqualTo("Robe");
        assertThat(current.priceAmount()).isEqualTo(10_000L);
        assertThat(current.stockQuantity()).isEqualTo(4);
        assertThat(current.status()).isEqualTo(ProductStatus.DRAFT);
    }

    @Test
    void sameContentIgnoresBlankDescriptionAndSpaces() {
        var a = new ProductRequest(" Robe ", " ", 5L, null, null, null, null, null, null, null, null, null, null);
        var b = new ProductRequest("Robe", null, 5L, null, null, null, null, null, 0, null, null, null, null);

        assertThat(ImportMerge.sameContent(a, b)).isTrue();
    }

    @Test
    void sameContentDetectsEveryChange() {
        var base = existing();

        assertThat(ImportMerge.sameContent(base, base)).isTrue();
        assertThat(ImportMerge.sameContent(base, withPrice(base, 1L))).isFalse();
        assertThat(ImportMerge.sameContent(base, withStock(base, 8))).isFalse();
        assertThat(ImportMerge.sameContent(base, withName(base, "Autre"))).isFalse();
    }

    @Test
    void sameContentComparesVariantsByOptionsNotByIds() {
        Map<String, String> m = Map.of("Taille", "M");
        var a = withVariants(UUID.randomUUID(), m, 3);
        var b = withVariants(UUID.randomUUID(), m, 3);

        assertThat(ImportMerge.sameContent(a, b)).isTrue();
        assertThat(ImportMerge.sameContent(a, withVariants(UUID.randomUUID(), m, 4)))
                .isFalse();
    }

    private static ProductRequest withVariants(UUID id, Map<String, String> options, int stock) {
        return new ProductRequest(
                "T",
                null,
                1L,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                List.of(new VariantRequest(id, options, "X", 1L, stock)),
                null,
                null);
    }

    private static ProductRequest withPrice(ProductRequest r, long price) {
        return new ProductRequest(
                r.name(),
                r.description(),
                price,
                r.compareAtAmount(),
                null,
                r.status(),
                r.categoryId(),
                null,
                r.stockQuantity(),
                null,
                null,
                null,
                null);
    }

    private static ProductRequest withStock(ProductRequest r, int stock) {
        return new ProductRequest(
                r.name(),
                r.description(),
                r.priceAmount(),
                r.compareAtAmount(),
                null,
                r.status(),
                r.categoryId(),
                null,
                stock,
                null,
                null,
                null,
                null);
    }

    private static ProductRequest withName(ProductRequest r, String name) {
        return new ProductRequest(
                name,
                r.description(),
                r.priceAmount(),
                r.compareAtAmount(),
                null,
                r.status(),
                r.categoryId(),
                null,
                r.stockQuantity(),
                null,
                null,
                null,
                null);
    }

    @Test
    void importedImagesReplaceCurrentOnesAndOtherwiseTheyStay() {
        var old = List.of(new ProductImage(UUID.randomUUID(), "https://img.butiki.ci/old.webp", null));
        var fresh = List.of(new ProductImage(UUID.randomUUID(), "https://img.butiki.ci/new.webp", null));
        var withImages =
                new ProductRequest("Robe", null, 10_000L, null, null, null, null, null, 1, null, null, old, null);

        assertThat(ImportMerge.merge(withImages, line(null, 5_000, null, null), null, fresh)
                        .images())
                .isEqualTo(fresh);
        assertThat(ImportMerge.merge(withImages, line(null, 5_000, null, null), null, List.of())
                        .images())
                .isEqualTo(old);
        assertThat(ImportMerge.merge(null, line(null, 5_000, null, null), null, fresh)
                        .images())
                .isEqualTo(fresh);
    }
}
