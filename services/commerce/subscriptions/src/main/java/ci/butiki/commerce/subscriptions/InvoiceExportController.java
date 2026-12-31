package ci.butiki.commerce.subscriptions;

import ci.butiki.security.RecentAuth;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Export comptable")
class InvoiceExportController {

    private final InvoiceExport export;

    InvoiceExportController(InvoiceExport export) {
        this.export = export;
    }

    @GetMapping("/shops/{shopId}/exports/invoices.csv")
    @PreAuthorize("@shopAccess.owns(#shopId)")
    @RecentAuth
    @Operation(
            operationId = "exportInvoices",
            summary = "Exporter les factures d'abonnement",
            description = "CSV des factures émises pendant la période, une ligne par ligne de facture (les frais de"
                    + " paiement ont la leur). Jours de la boutique, au plus 366, pas dans le futur ; au plus 20 000"
                    + " lignes. Réservé au propriétaire, avec une authentification de moins de 10 minutes.")
    @ApiResponse(
            responseCode = "200",
            description = "Le fichier CSV",
            content = @Content(mediaType = "text/csv", schema = @Schema(type = "string", format = "binary")))
    @ApiResponse(responseCode = "400", description = "export.invalid-period", content = @Content)
    @ApiResponse(
            responseCode = "403",
            description = "auth.forbidden : réservé au propriétaire ; auth.reauthentication-required ;"
                    + " plan.feature-unavailable",
            content = @Content)
    @ApiResponse(responseCode = "422", description = "export.too-large", content = @Content)
    ResponseEntity<byte[]> exportInvoices(
            @PathVariable UUID shopId,
            @Parameter(description = "Premier jour") @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
                    LocalDate from,
            @Parameter(description = "Dernier jour") @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
                    LocalDate to,
            @Parameter(description = "Langue des colonnes : fr ou en") @RequestParam(defaultValue = "fr") String lang) {
        return export.export(from, to, lang);
    }
}
