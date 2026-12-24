package ci.butiki.commerce.orders;

import ci.butiki.security.StaffAccess;
import ci.butiki.security.StaffPermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Commandes de la boutique, pour le propriétaire et ses employés : l'accès à {@code /shops/{shopId}/…} est
 * vérifié avant d'arriver ici, et la boutique courante est posée.
 */
@RestController
@RequestMapping("/shops/{shopId}/orders")
@Tag(name = "Commandes")
class MerchantOrderController {

    private final MerchantOrders orders;

    MerchantOrderController(MerchantOrders orders) {
        this.orders = orders;
    }

    @StaffAccess(StaffPermission.ORDERS)
    @GetMapping
    @Operation(
            summary = "Lister les commandes",
            description = "Les plus récentes d'abord, filtrables par statut. 100 commandes par page au plus.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "400", description = "order.invalid : statut inconnu")
    OrderPage listOrders(
            @PathVariable UUID shopId,
            @RequestParam(required = false) OrderStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return orders.list(status, page, size);
    }

    @StaffAccess(StaffPermission.ORDERS)
    @GetMapping("/{orderId}")
    @Operation(summary = "Lire une commande", description = "Avec son historique et les statuts possibles ensuite.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "404", description = "order.not-found")
    OrderDetail getOrder(@PathVariable UUID shopId, @PathVariable UUID orderId) {
        return orders.get(orderId);
    }

    @StaffAccess(StaffPermission.ORDERS)
    @PostMapping("/{orderId}/status")
    @Operation(
            summary = "Changer le statut",
            description = "PREPARING, SHIPPED, DELIVERED ou CANCELLED. Redemander le statut déjà atteint rend la"
                    + " commande sans rien changer. La livraison sort le stock, l'annulation le rend.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "400", description = "order.invalid (champs dans fields)")
    @ApiResponse(responseCode = "404", description = "order.not-found")
    @ApiResponse(
            responseCode = "409",
            description = "order.transition-forbidden (from, to) ou order.conflict : modifiée entre-temps,"
                    + " relire puis réessayer")
    OrderDetail changeStatus(
            @PathVariable UUID shopId, @PathVariable UUID orderId, @Valid @RequestBody OrderStatusRequest body) {
        return orders.changeStatus(orderId, body.status());
    }

    @PostMapping("/{orderId}/refund")
    @Operation(
            summary = "Rembourser une commande",
            description = "TRANSFER_FROM_STORE : Paiements rend le prix au numéro du payeur, depuis le magasin de la"
                    + " boutique, tant que le reversement n'est pas parti. DECLARED_BY_MERCHANT : le commerçant a"
                    + " remboursé lui-même (amount et declaredOn obligatoires). Les frais d'encaissement ne sont pas"
                    + " rendus. Redemander le remboursement d'une commande déjà remboursée ne change rien, sauf pour"
                    + " déclarer un remboursement quand le transfert est bloqué. Réservé au propriétaire.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "400", description = "order.invalid (champs dans fields)")
    @ApiResponse(responseCode = "403", description = "auth.forbidden : réservé au propriétaire de la boutique")
    @ApiResponse(responseCode = "404", description = "order.not-found")
    @ApiResponse(responseCode = "409", description = "order.transition-forbidden ou order.conflict")
    @PreAuthorize("@shopAccess.owns(#shopId)")
    OrderDetail refund(@PathVariable UUID shopId, @PathVariable UUID orderId, @Valid @RequestBody RefundRequest body) {
        return orders.refund(orderId, body);
    }
}
