package ci.butiki.identity.web;

import ci.butiki.identity.privacy.AccountDeletions;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** Annulation par le lien envoyé avec la demande : sans connexion, le jeton suffit. */
@RestController
@Tag(name = "Données personnelles")
class DeletionCancelController {

    @Schema(name = "DeletionCancellation")
    record Cancellation(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String token) {}

    private final AccountDeletions deletions;

    DeletionCancelController(AccountDeletions deletions) {
        this.deletions = deletions;
    }

    @PostMapping("/auth/deletion/cancel")
    @Operation(operationId = "cancelDeletionByLink", summary = "Annuler une suppression avec le lien reçu")
    @ApiResponse(responseCode = "204", description = "Annulée, ou déjà sans effet")
    @ApiResponse(responseCode = "404", description = "privacy.unknown-link")
    @ApiResponse(responseCode = "409", description = "privacy.deletion-started")
    ResponseEntity<Void> cancel(@RequestBody Cancellation cancellation) {
        deletions.cancelByToken(cancellation.token());
        return ResponseEntity.noContent().build();
    }
}
