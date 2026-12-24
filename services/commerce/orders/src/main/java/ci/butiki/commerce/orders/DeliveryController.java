package ci.butiki.commerce.orders;

import ci.butiki.security.StaffAccess;
import ci.butiki.security.StaffPermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Réglages de livraison, pour le propriétaire et ses employés : l'accès à {@code /shops/{shopId}/…} est vérifié
 * avant d'arriver ici, et la boutique courante est posée.
 */
@StaffAccess(StaffPermission.DELIVERY)
@RestController
@RequestMapping("/shops/{shopId}/delivery")
@Tag(name = "Livraison")
class DeliveryController {

    private final Delivery delivery;

    DeliveryController(Delivery delivery) {
        this.delivery = delivery;
    }

    @GetMapping
    @Operation(summary = "Réglages de livraison", description = "Zones dans l'ordre de création.")
    DeliveryResponse getDelivery(@PathVariable UUID shopId) {
        return delivery.get();
    }

    @PutMapping("/options")
    @Operation(
            summary = "Enregistrer les options",
            description = "Retrait, paiement à la livraison, livraison offerte.")
    @ApiResponse(responseCode = "400", description = "delivery.invalid (champs dans fields)")
    @ApiResponse(responseCode = "409", description = "delivery.conflict : modifiées entre-temps")
    DeliveryResponse saveDeliveryOptions(@PathVariable UUID shopId, @RequestBody DeliveryOptionsRequest body) {
        return delivery.saveOptions(body);
    }

    @PostMapping("/zones")
    @Operation(summary = "Ajouter une zone")
    @ApiResponse(responseCode = "201", description = "Zone créée")
    @ApiResponse(responseCode = "400", description = "delivery.invalid (champs dans fields)")
    @ApiResponse(
            responseCode = "409",
            description = "delivery.area-taken (communes dans areas) ou delivery.too-many-zones")
    ResponseEntity<DeliveryResponse.Zone> createZone(@PathVariable UUID shopId, @RequestBody ZoneRequest body) {
        DeliveryResponse.Zone zone = delivery.createZone(body);
        return ResponseEntity.created(URI.create("/shops/" + shopId + "/delivery/zones/" + zone.id()))
                .body(zone);
    }

    @PutMapping("/zones/{zoneId}")
    @Operation(summary = "Modifier une zone", description = "Remplace nom, communes, prix et délai.")
    @ApiResponse(responseCode = "400", description = "delivery.invalid (champs dans fields)")
    @ApiResponse(responseCode = "404", description = "delivery.zone-not-found")
    @ApiResponse(responseCode = "409", description = "delivery.area-taken (communes dans areas)")
    DeliveryResponse.Zone updateZone(
            @PathVariable UUID shopId, @PathVariable UUID zoneId, @RequestBody ZoneRequest body) {
        return delivery.updateZone(zoneId, body);
    }

    @DeleteMapping("/zones/{zoneId}")
    @Operation(summary = "Supprimer une zone")
    @ApiResponse(responseCode = "204", description = "Zone supprimée")
    @ApiResponse(responseCode = "404", description = "delivery.zone-not-found")
    ResponseEntity<Void> deleteZone(@PathVariable UUID shopId, @PathVariable UUID zoneId) {
        delivery.deleteZone(zoneId);
        return ResponseEntity.noContent().build();
    }
}
