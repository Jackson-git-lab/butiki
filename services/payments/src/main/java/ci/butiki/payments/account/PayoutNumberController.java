package ci.butiki.payments.account;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.Locale;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Compte de paiement")
@RequestMapping("/shops/{shopId}/payment-account/payout-number")
@PreAuthorize("@shopAccess.owns(#shopId)")
class PayoutNumberController {

    record NewNumber(String payoutNumber) {
        @Override
        public String toString() {
            return "NewNumber[***]";
        }
    }

    record Confirmation(String code) {
        @Override
        public String toString() {
            return "Confirmation[***]";
        }
    }

    private final PayoutNumbers numbers;

    PayoutNumberController(PayoutNumbers numbers) {
        this.numbers = numbers;
    }

    @GetMapping
    @Operation(summary = "Lire le changement de numéro en cours")
    PayoutNumberResponse get(@PathVariable UUID shopId) {
        return numbers.view(shopId);
    }

    @PostMapping
    @Operation(
            summary = "Demander à changer de numéro Wave",
            description = "Envoie un code au nouveau numéro. Exige une connexion de moins de 10 minutes.")
    @ApiResponse(responseCode = "200", description = "Code envoyé")
    @ApiResponse(responseCode = "400", description = "payment-account.invalid ou phone.invalid")
    @ApiResponse(responseCode = "403", description = "auth.reauthentication-required")
    @ApiResponse(
            responseCode = "409",
            description = "payment-account.not-ready, payment-account.same-number ou"
                    + " payment-account.number-changed-recently")
    @ApiResponse(responseCode = "429", description = "otp.resend-too-soon, otp.too-many ou otp.locked")
    @ApiResponse(responseCode = "503", description = "payment-account.unavailable")
    PayoutNumberResponse request(
            @PathVariable UUID shopId, @RequestBody NewNumber body, @AuthenticationPrincipal Jwt jwt, Locale locale) {
        return numbers.request(
                shopId,
                UUID.fromString(jwt.getSubject()),
                jwt.getClaimAsInstant("auth_time"),
                body.payoutNumber(),
                locale.getLanguage(),
                jwt.getTokenValue());
    }

    @PostMapping("/confirm")
    @Operation(
            summary = "Confirmer le nouveau numéro avec son code",
            description = "Prévient l'ancien numéro et le propriétaire, puis retient les reversements 24 h.")
    @ApiResponse(responseCode = "200", description = "Changement enregistré, appliqué à effectiveAt")
    @ApiResponse(responseCode = "400", description = "payment-account.invalid, otp.invalid ou otp.expired")
    @ApiResponse(responseCode = "403", description = "auth.reauthentication-required")
    @ApiResponse(
            responseCode = "409",
            description = "payment-account.not-ready, payment-account.no-number-change ou"
                    + " payment-account.number-changed-recently")
    @ApiResponse(responseCode = "429", description = "otp.locked ou otp.too-many")
    @ApiResponse(responseCode = "503", description = "payment-account.unavailable")
    PayoutNumberResponse confirm(
            @PathVariable UUID shopId, @RequestBody Confirmation body, @AuthenticationPrincipal Jwt jwt) {
        return numbers.confirm(shopId, jwt.getClaimAsInstant("auth_time"), body.code(), jwt.getTokenValue());
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Annuler le changement pendant la retenue")
    @ApiResponse(responseCode = "409", description = "payment-account.no-number-change")
    void cancel(@PathVariable UUID shopId, @AuthenticationPrincipal Jwt jwt) {
        numbers.cancel(shopId, UUID.fromString(jwt.getSubject()));
    }
}
