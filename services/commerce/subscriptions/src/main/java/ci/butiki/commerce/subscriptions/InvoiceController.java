package ci.butiki.commerce.subscriptions;

import ci.butiki.commerce.tenancy.ShopContext;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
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
    @Operation(
            operationId = "downloadInvoice",
            summary = "Télécharger une facture",
            description = "Le PDF, lu dans le compartiment privé et envoyé en pièce jointe. Réservé au propriétaire.")
    @ApiResponse(
            responseCode = "200",
            description = "Le PDF de la facture",
            content = @Content(mediaType = "application/pdf", schema = @Schema(type = "string", format = "binary")))
    @ApiResponse(responseCode = "403", description = "auth.forbidden : réservé au propriétaire", content = @Content)
    @ApiResponse(responseCode = "404", description = "invoice.not-found", content = @Content)
    @ApiResponse(
            responseCode = "409",
            description = "invoice.pdf-pending : le PDF n'est pas encore prêt",
            content = @Content)
    ResponseEntity<byte[]> download(@PathVariable UUID shopId, @PathVariable UUID invoiceId) {
        Invoices.Download invoice = invoices.download(ShopContext.require(), invoiceId);
        return ResponseEntity.ok()
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment()
                                .filename(invoice.fileName())
                                .build()
                                .toString())
                .contentType(MediaType.APPLICATION_PDF)
                .body(invoice.content());
    }
}
