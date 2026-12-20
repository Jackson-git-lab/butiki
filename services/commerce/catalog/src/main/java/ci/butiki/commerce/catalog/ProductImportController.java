package ci.butiki.commerce.catalog;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.UUID;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Import de produits par fichier CSV : propriétaire de la boutique, offres qui incluent l'import. */
@RestController
@RequestMapping("/shops/{shopId}/products/import")
@Tag(name = "Catalogue")
class ProductImportController {

    private static final MediaType CSV = new MediaType("text", "csv", java.nio.charset.StandardCharsets.UTF_8);

    private final ProductImports imports;

    ProductImportController(ProductImports imports) {
        this.imports = imports;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("@shopAccess.owns(#shopId)")
    @Operation(
            summary = "Importer des produits (CSV)",
            description = "Fichier CSV en UTF-8, 2 Mo et 2 000 lignes au plus. Les produits sont repérés par leur"
                    + " référence (SKU) : un SKU connu est mis à jour, un SKU nouveau est créé en brouillon. Avec"
                    + " dryRun=true, rien n'est écrit : le rapport dit ce qui se passerait, ligne par ligne. Les"
                    + " images ne sont pas importées dans cette version.")
    @ApiResponse(responseCode = "200", description = "Rapport par ligne : créé, mis à jour, inchangé, erreur ou ignoré")
    @ApiResponse(
            responseCode = "400",
            description = "import.missing-columns, import.invalid-encoding, import.too-many-rows,"
                    + " import.too-many-columns, import.cell-too-long, import.malformed, import.empty")
    @ApiResponse(responseCode = "403", description = "plan.feature-unavailable : l'offre n'inclut pas l'import")
    @ApiResponse(responseCode = "409", description = "catalog.quota-reached ; remaining : produits encore acceptés")
    @ApiResponse(responseCode = "413", description = "import.too-large : plus de 2 Mo")
    ImportReport importProducts(
            @PathVariable UUID shopId,
            @RequestParam("file") MultipartFile file,
            @RequestParam(defaultValue = "false") boolean dryRun) {
        if (file.getSize() > ImportLimits.MAX_BYTES) {
            throw ImportRejectedException.tooLarge();
        }
        try {
            return imports.run(shopId, file.getBytes(), dryRun);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @GetMapping(value = "/template.csv", produces = "text/csv;charset=UTF-8")
    @PreAuthorize("@shopAccess.owns(#shopId)")
    @Operation(
            summary = "Modèle de fichier d'import",
            description = "CSV avec les colonnes attendues et trois lignes d'exemple, à ouvrir dans un tableur.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "403", description = "plan.feature-unavailable")
    ResponseEntity<byte[]> template(@PathVariable UUID shopId) {
        imports.requireFeature(shopId);
        return ResponseEntity.ok()
                .contentType(CSV)
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment()
                                .filename("modele-import-produits.csv")
                                .build()
                                .toString())
                .body(ImportTemplate.bytes());
    }
}
