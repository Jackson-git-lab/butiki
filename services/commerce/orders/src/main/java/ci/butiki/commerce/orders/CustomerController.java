package ci.butiki.commerce.orders;

import ci.butiki.security.RecentAuth;
import ci.butiki.security.StaffAccess;
import ci.butiki.security.StaffPermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Clients de la boutique, pour le propriétaire et ses employés : l'accès à {@code /shops/{shopId}/…} est vérifié
 * avant d'arriver ici, et la boutique courante est posée. L'export et l'effacement sont réservés au propriétaire,
 * avec une authentification récente.
 */
@RestController
@RequestMapping("/shops/{shopId}/customers")
@Tag(name = "Clients")
class CustomerController {

    private final MerchantCustomers customers;

    CustomerController(MerchantCustomers customers) {
        this.customers = customers;
    }

    @StaffAccess(StaffPermission.CUSTOMERS)
    @GetMapping
    @Operation(
            summary = "Lister les clients",
            description = "Les derniers acheteurs d'abord. La recherche porte sur le nom, le téléphone et l'e-mail."
                    + " Les clients effacés n'y figurent plus. 100 clients par page au plus.")
    CustomerPage listCustomers(
            @PathVariable UUID shopId,
            @Parameter(description = "Texte cherché dans le nom, le téléphone ou l'e-mail")
                    @RequestParam(required = false)
                    String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return customers.list(q, page, size);
    }

    @StaffAccess(StaffPermission.CUSTOMERS)
    @GetMapping("/{customerId}")
    @Operation(
            summary = "Lire la fiche d'un client",
            description = "Coordonnées, consentements, adresses de livraison et 50 dernières commandes.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "404", description = "customer.not-found")
    CustomerDetail getCustomer(@PathVariable UUID shopId, @PathVariable UUID customerId) {
        return customers.get(customerId);
    }

    @StaffAccess(StaffPermission.CUSTOMERS)
    @PutMapping("/{customerId}")
    @Operation(
            summary = "Corriger le nom et l'e-mail d'un client",
            description = "Remplace le nom et l'e-mail. Le téléphone ne change pas : il identifie le client.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "400", description = "customer.invalid (champs dans fields)")
    @ApiResponse(responseCode = "404", description = "customer.not-found")
    @ApiResponse(responseCode = "409", description = "customer.email-taken, customer.erased ou customer.conflict")
    CustomerResponse updateCustomer(
            @PathVariable UUID shopId, @PathVariable UUID customerId, @RequestBody CustomerRequest body) {
        return customers.update(customerId, body);
    }

    @StaffAccess(StaffPermission.CUSTOMERS)
    @PostMapping("/{customerId}/marketing-consent/revoke")
    @Operation(
            summary = "Retirer un consentement marketing",
            description = "Retire le consentement SMS ou e-mail du client (sms ou email à false). Un consentement ne se"
                    + " donne pas ici : seul le client le donne, à la commande. Redemander ne change rien.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "400", description = "customer.invalid (champs dans fields)")
    @ApiResponse(responseCode = "404", description = "customer.not-found")
    CustomerResponse revokeMarketingConsent(
            @PathVariable UUID shopId, @PathVariable UUID customerId, @RequestBody ConsentRevocationRequest body) {
        return customers.revokeConsents(customerId, body);
    }

    @GetMapping("/{customerId}/export")
    @Operation(
            summary = "Exporter les données d'un client",
            description = "Fiche, adresses et commandes complètes, en JSON à télécharger. Réservé au propriétaire,"
                    + " avec une authentification de moins de 10 minutes.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(
            responseCode = "403",
            description = "auth.forbidden : réservé au propriétaire de la boutique ; auth.reauthentication-required")
    @ApiResponse(responseCode = "404", description = "customer.not-found")
    @PreAuthorize("@shopAccess.owns(#shopId)")
    @RecentAuth
    ResponseEntity<CustomerExport> exportCustomer(@PathVariable UUID shopId, @PathVariable UUID customerId) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"client-" + customerId + ".json\"")
                .body(customers.export(customerId));
    }

    @PostMapping("/{customerId}/erasure")
    @Operation(
            summary = "Effacer un client",
            description = "Supprime nom, téléphone, e-mail, consentements, adresses et lien avec son compte, y compris"
                    + " dans ses commandes, qui restent pour la comptabilité avec leurs montants. Irréversible."
                    + " Les liens de suivi de ses commandes cessent de fonctionner. Refusé tant qu'une de ses"
                    + " commandes n'est pas terminée. Redemander l'effacement rend le même résultat. Réservé au"
                    + " propriétaire, avec une authentification de moins de 10 minutes.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(
            responseCode = "403",
            description = "auth.forbidden : réservé au propriétaire de la boutique ; auth.reauthentication-required")
    @ApiResponse(responseCode = "404", description = "customer.not-found")
    @ApiResponse(responseCode = "409", description = "customer.orders-in-progress ou customer.conflict")
    @PreAuthorize("@shopAccess.owns(#shopId)")
    @RecentAuth
    CustomerErasureResponse eraseCustomer(@PathVariable UUID shopId, @PathVariable UUID customerId) {
        return customers.erase(customerId);
    }
}
