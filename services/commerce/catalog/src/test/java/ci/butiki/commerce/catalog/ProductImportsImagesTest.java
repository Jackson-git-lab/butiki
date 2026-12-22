package ci.butiki.commerce.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ci.butiki.commerce.tenancy.Country;
import ci.butiki.commerce.tenancy.PlanLimits;
import ci.butiki.commerce.tenancy.ShopCountries;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** Colonne image de l'import : avertissements, simulation sans téléchargement, images transmises à l'écriture. */
class ProductImportsImagesTest {

    private static final String CSV = "sku;nom;prix;image\nA;Robe;1500;https://exemple.test/a.jpg\n";

    private final UUID shop = UUID.randomUUID();
    private final ProductImportStore store = mock(ProductImportStore.class);
    private final ImportImages images = mock(ImportImages.class);
    private ProductImports imports;

    @BeforeEach
    void setUp() {
        var limits = mock(PlanLimits.class);
        when(limits.forShop(shop))
                .thenReturn(Optional.of(new PlanLimits.Limits("pro", 100, null, true, Set.of(PlanLimits.CSV_IMPORT))));
        when(limits.includes(shop, PlanLimits.CSV_IMPORT)).thenReturn(true);
        var countries = mock(ShopCountries.class);
        when(countries.of(shop)).thenReturn(Country.CI);
        when(store.categories()).thenReturn(Map.of());
        when(store.existing(any())).thenReturn(Map.of());
        when(store.remainingProducts()).thenReturn(100);
        when(store.write(any(), any(), any(), any()))
                .thenReturn(new ProductImportStore.BatchResult(List.of("a"), Map.of()));
        imports = new ProductImports(store, limits, countries, images);
    }

    private ImportReport run(boolean dryRun) {
        return imports.run(shop, CSV.getBytes(java.nio.charset.StandardCharsets.UTF_8), dryRun);
    }

    private static List<String> warnings(ImportReport report) {
        return report.lines().getFirst().warnings().stream()
                .map(ImportReport.Issue::code)
                .toList();
    }

    @Test
    void warnsThatImagesAreIgnoredWhenTheyCannotBeImported() {
        when(images.available()).thenReturn(false);

        assertThat(warnings(run(false))).containsExactly("image-ignored");
        verify(images, never()).importFor(any(), any());
    }

    @Test
    void dryRunNeverDownloadsAndOnlyChecksTheShape() {
        when(images.available()).thenReturn(true);
        when(images.check("https://exemple.test/a.jpg")).thenReturn("image-blocked");

        var report = run(true);

        assertThat(warnings(report)).containsExactly("image-blocked");
        verify(images, never()).importFor(any(), any());
        verify(store, never()).write(any(), any(), any(), any());
    }

    @Test
    void dryRunWithAValidAddressSaysNothing() {
        when(images.available()).thenReturn(true);

        assertThat(warnings(run(true))).isEmpty();
    }

    @Test
    void realImportPassesDownloadedImagesToTheWriteAndReportsProblems() {
        when(images.available()).thenReturn(true);
        var image = new ProductImage(UUID.randomUUID(), "https://img.butiki.ci/1.webp", null);
        when(images.importFor(any(), any()))
                .thenReturn(new ImportImages.Result(
                        Map.of("a", List.of(image)), List.of(new ImportImages.Problem(2, "image-unreachable"))));

        var report = run(false);

        assertThat(warnings(report)).containsExactly("image-unreachable");
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, List<ProductImage>>> captor = ArgumentCaptor.forClass(Map.class);
        verify(store).write(any(), any(), any(), captor.capture());
        assertThat(captor.getValue()).containsEntry("a", List.of(image));
    }
}
