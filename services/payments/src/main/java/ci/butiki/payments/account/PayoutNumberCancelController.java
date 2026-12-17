package ci.butiki.payments.account;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** Lien d'annulation reçu par SMS ou e-mail : sans connexion, le jeton suffit. */
@RestController
@Tag(name = "Compte de paiement")
class PayoutNumberCancelController {

    record Cancellation(String token) {
        @Override
        public String toString() {
            return "Cancellation[***]";
        }
    }

    private final PayoutNumbers numbers;

    PayoutNumberCancelController(PayoutNumbers numbers) {
        this.numbers = numbers;
    }

    @PostMapping("/payments/public/payout-number/cancel")
    @Operation(summary = "Annuler un changement de numéro avec le lien reçu")
    @ApiResponse(responseCode = "204", description = "Changement annulé")
    @ApiResponse(responseCode = "404", description = "Lien inconnu, ou numéro déjà changé")
    ResponseEntity<Void> cancel(@RequestBody Cancellation body) {
        return ResponseEntity.status(numbers.cancelByLink(body.token()) ? HttpStatus.NO_CONTENT : HttpStatus.NOT_FOUND)
                .build();
    }
}
