package ci.butiki.commerce.orders;

import ci.butiki.security.StaffAccess;
import ci.butiki.security.StaffPermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.net.URI;
import java.util.List;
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

/** Points de retrait, pour le propriétaire et les employés qui gèrent la livraison (offre Business). */
@StaffAccess(StaffPermission.DELIVERY)
@RestController
@RequestMapping("/shops/{shopId}/delivery/pickup-points")
@Tag(name = "Livraison")
class PickupPointController {

    private final PickupPoints pickupPoints;

    PickupPointController(PickupPoints pickupPoints) {
        this.pickupPoints = pickupPoints;
    }

    @GetMapping
    @Operation(summary = "Lister les points de retrait", description = "Actifs ou non, dans l'ordre d'ajout.")
    @ApiResponse(responseCode = "200", description = "Les points de retrait")
    @ApiResponse(responseCode = "403", description = "plan.feature-unavailable : l'offre n'inclut pas les points")
    List<PickupPointResponse> listPickupPoints(@PathVariable UUID shopId) {
        return pickupPoints.list();
    }

    @PostMapping
    @Operation(summary = "Ajouter un point de retrait", description = "Dix au plus par boutique.")
    @ApiResponse(responseCode = "201", description = "Point créé")
    @ApiResponse(responseCode = "400", description = "delivery.invalid (champs dans fields)")
    @ApiResponse(responseCode = "403", description = "plan.feature-unavailable")
    @ApiResponse(responseCode = "409", description = "delivery.too-many-pickup-points")
    ResponseEntity<PickupPointResponse> createPickupPoint(
            @PathVariable UUID shopId, @RequestBody PickupPointRequest body) {
        PickupPointResponse point = pickupPoints.create(body);
        return ResponseEntity.created(URI.create("/shops/" + shopId + "/delivery/pickup-points/" + point.id()))
                .body(point);
    }

    @PutMapping("/{pointId}")
    @Operation(summary = "Modifier un point de retrait", description = "Remplace tous les champs.")
    @ApiResponse(responseCode = "200", description = "Point modifié")
    @ApiResponse(responseCode = "400", description = "delivery.invalid (champs dans fields)")
    @ApiResponse(responseCode = "403", description = "plan.feature-unavailable")
    @ApiResponse(responseCode = "404", description = "delivery.pickup-point-not-found")
    @ApiResponse(responseCode = "409", description = "delivery.conflict : modifié entre-temps")
    PickupPointResponse updatePickupPoint(
            @PathVariable UUID shopId, @PathVariable UUID pointId, @RequestBody PickupPointRequest body) {
        return pickupPoints.update(pointId, body);
    }

    @DeleteMapping("/{pointId}")
    @Operation(
            summary = "Supprimer un point de retrait",
            description = "Les commandes déjà passées gardent son nom et son adresse.")
    @ApiResponse(responseCode = "204", description = "Point supprimé")
    @ApiResponse(responseCode = "403", description = "plan.feature-unavailable")
    @ApiResponse(responseCode = "404", description = "delivery.pickup-point-not-found")
    ResponseEntity<Void> deletePickupPoint(@PathVariable UUID shopId, @PathVariable UUID pointId) {
        pickupPoints.delete(pointId);
        return ResponseEntity.noContent().build();
    }
}
