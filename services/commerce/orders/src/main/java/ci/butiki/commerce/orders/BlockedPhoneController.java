package ci.butiki.commerce.orders;

import ci.butiki.security.StaffAccess;
import ci.butiki.security.StaffPermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Numéros bloqués de la boutique, pour le propriétaire et les employés qui gèrent les clients. */
@StaffAccess(StaffPermission.CUSTOMERS)
@RestController
@RequestMapping("/shops/{shopId}/blocked-phones")
@Tag(name = "Clients")
class BlockedPhoneController {

    private final BlockedPhones blockedPhones;

    BlockedPhoneController(BlockedPhones blockedPhones) {
        this.blockedPhones = blockedPhones;
    }

    @GetMapping
    @Operation(
            summary = "Lister les numéros bloqués",
            description = "Les derniers bloqués d'abord. 100 numéros par page au plus.")
    BlockedPhonePage listBlockedPhones(
            @PathVariable UUID shopId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return blockedPhones.list(page, size);
    }

    @PostMapping
    @Operation(
            summary = "Bloquer un numéro",
            description = "Les nouvelles commandes passées avec ce numéro sont refusées, sans que l'acheteur sache"
                    + " pourquoi. Les commandes déjà passées ne changent pas. Redemander ne change rien.")
    @ApiResponse(responseCode = "201", description = "Numéro bloqué")
    @ApiResponse(responseCode = "200", description = "Numéro déjà bloqué")
    @ApiResponse(responseCode = "400", description = "blocked-phone.invalid")
    ResponseEntity<BlockedPhoneResponse> blockPhone(@PathVariable UUID shopId, @RequestBody BlockedPhoneRequest body) {
        BlockedPhones.Blocking blocking = blockedPhones.block(body.phone());
        return ResponseEntity.status(blocking.created() ? HttpStatus.CREATED : HttpStatus.OK)
                .body(blocking.block());
    }

    @DeleteMapping("/{blockedPhoneId}")
    @Operation(summary = "Débloquer un numéro", description = "Sans effet s'il n'est plus bloqué.")
    @ApiResponse(responseCode = "204", description = "Numéro débloqué")
    ResponseEntity<Void> unblockPhone(@PathVariable UUID shopId, @PathVariable UUID blockedPhoneId) {
        blockedPhones.unblock(blockedPhoneId);
        return ResponseEntity.noContent().build();
    }
}
