package ci.butiki.commerce.subscriptions;

import ci.butiki.commerce.tenancy.ShopContext;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Abonnement")
class InvoiceController {

    private final Invoices invoices;

    InvoiceController(Invoices invoices) {
        this.invoices = invoices;
    }

    @GetMapping("/shops/{shopId}/invoices")
    @PreAuthorize("@shopAccess.owns(#shopId)")
    @Transactional(readOnly = true)
    @Operation(
            operationId = "listInvoices",
            summary = "Factures de la boutique",
            description = "Les factures d'abonnement, les plus récentes d'abord. pdfAvailable est faux tant que le PDF"
                    + " n'est pas rangé (quelques minutes au plus). Réservé au propriétaire.")
    @ApiResponse(responseCode = "200", description = "La liste")
    @ApiResponse(responseCode = "403", description = "auth.forbidden : réservé au propriétaire")
    List<Invoices.Summary> list(@PathVariable UUID shopId) {
        return invoices.list(ShopContext.require());
    }

    @GetMapping("/shops/{shopId}/invoices/{invoiceId}/pdf")
    @PreAuthorize("@shopAccess.owns(#shopId)")
    @Transactional(readOnly = true)
    @Operation(
            operationId = "downloadInvoice",
            summary = "Télécharger une facture",
            description = "Redirige (302) vers une URL signée du compartiment privé, valable 5 minutes, qui force le"
                    + " téléchargement. Réservé au propriétaire.")
    @ApiResponse(responseCode = "302", description = "URL signée dans Location")
    @ApiResponse(responseCode = "403", description = "auth.forbidden : réservé au propriétaire")
    @ApiResponse(responseCode = "404", description = "invoice.not-found")
    @ApiResponse(responseCode = "409", description = "invoice.pdf-pending : le PDF n'est pas encore prêt")
    ResponseEntity<Void> download(@PathVariable UUID shopId, @PathVariable UUID invoiceId) {
        URI url = invoices.downloadUrl(ShopContext.require(), invoiceId);
        return ResponseEntity.status(HttpStatus.FOUND)
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .location(url)
                .build();
    }
}
