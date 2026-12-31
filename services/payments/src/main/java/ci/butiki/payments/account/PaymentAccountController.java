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
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Compte de paiement")
@RequestMapping("/shops/{shopId}/payment-account")
@PreAuthorize("@shopAccess.owns(#shopId)")
class PaymentAccountController {

    record NumberCodeRequest(String payoutNumber) {
        @Override
        public String toString() {
            return "NumberCodeRequest[***]";
        }
    }

    private final PaymentAccounts accounts;

    PaymentAccountController(PaymentAccounts accounts) {
        this.accounts = accounts;
    }

    @GetMapping
    @Operation(summary = "Lire son compte de paiement", description = "Réservé au propriétaire de la boutique.")
    @ApiResponse(responseCode = "200", description = "Statut NOT_STARTED si rien n'a été commencé")
    @ApiResponse(responseCode = "403", description = "auth.forbidden")
    PaymentAccountResponse get(@PathVariable UUID shopId) {
        return accounts.view(shopId);
    }

    @GetMapping("/options")
    @Operation(summary = "Listes du formulaire d'inscription", description = "Villes, communes et activités.")
    @ApiResponse(responseCode = "200", description = "Les listes, avec leurs identifiants")
    @ApiResponse(responseCode = "409", description = "payment-account.country-unavailable")
    @ApiResponse(responseCode = "503", description = "payment-account.unavailable")
    PaymentAccountOptions options(@PathVariable UUID shopId, @AuthenticationPrincipal Jwt jwt) {
        return accounts.options(shopId, jwt.getTokenValue());
    }

    @PostMapping
    @Operation(
            summary = "Activer le paiement en ligne",
            description = "Inscrit le commerçant chez Jèko et renvoie la page de vérification d'identité à ouvrir. Les"
                    + " données d'identité sont transmises à Jèko sans être gardées. Peut être rejoué après une panne.")
    @ApiResponse(responseCode = "200", description = "Compte, avec complianceUrl si une vérification est à faire")
    @ApiResponse(responseCode = "400", description = "payment-account.invalid, avec la liste des champs dans fields")
    @ApiResponse(
            responseCode = "403",
            description = "auth.forbidden, ou auth.reauthentication-required pour remplacer le numéro Wave")
    @ApiResponse(
            responseCode = "409",
            description = "payment-account.country-unavailable, payment-account.jeko-account-exists,"
                    + " payment-account.number-code-required, payment-account.already-active, payment-account.busy"
                    + " ou payment-account.closed")
    @ApiResponse(responseCode = "429", description = "otp.locked ou otp.too-many")
    @ApiResponse(responseCode = "422", description = "payment-account.rejected : refus de Jèko, raison dans reason")
    @ApiResponse(responseCode = "503", description = "payment-account.unavailable")
    PaymentAccountResponse open(
            @PathVariable UUID shopId, @RequestBody PaymentAccountRequest request, @AuthenticationPrincipal Jwt jwt) {
        return accounts.open(
                shopId,
                UUID.fromString(jwt.getSubject()),
                jwt.getClaimAsInstant("auth_time"),
                request,
                jwt.getTokenValue());
    }

    @PostMapping("/number-code")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(
            summary = "Envoyer un code pour remplacer le numéro Wave avant l'activation",
            description = "Le code part au nouveau numéro, puis accompagne le formulaire dans payoutNumberCode. Exige"
                    + " une connexion de moins de 10 minutes.")
    @ApiResponse(responseCode = "204", description = "Code envoyé")
    @ApiResponse(responseCode = "400", description = "payment-account.invalid ou phone.invalid")
    @ApiResponse(responseCode = "403", description = "auth.forbidden, auth.reauthentication-required")
    @ApiResponse(
            responseCode = "409",
            description = "payment-account.incomplete, payment-account.same-number, payment-account.already-active"
                    + " ou payment-account.closed")
    @ApiResponse(responseCode = "429", description = "otp.resend-too-soon, otp.too-many ou otp.locked")
    @ApiResponse(responseCode = "503", description = "payment-account.unavailable")
    void sendNumberCode(
            @PathVariable UUID shopId,
            @RequestBody NumberCodeRequest body,
            @AuthenticationPrincipal Jwt jwt,
            Locale locale) {
        accounts.sendNumberCode(
                shopId,
                jwt.getClaimAsInstant("auth_time"),
                body.payoutNumber(),
                locale.getLanguage(),
                jwt.getTokenValue());
    }

    @PostMapping("/compliance")
    @Operation(
            summary = "Obtenir un lien de vérification",
            description = "Après une vérification refusée ou abandonnée, ou une inscription interrompue.")
    @ApiResponse(responseCode = "200", description = "Compte, avec complianceUrl si une vérification est à faire")
    @ApiResponse(
            responseCode = "409",
            description = "payment-account.incomplete (formulaire à envoyer), payment-account.already-active,"
                    + " payment-account.busy ou payment-account.closed")
    @ApiResponse(responseCode = "503", description = "payment-account.unavailable")
    PaymentAccountResponse verify(@PathVariable UUID shopId, @AuthenticationPrincipal Jwt jwt) {
        return accounts.verify(shopId, UUID.fromString(jwt.getSubject()), jwt.getTokenValue());
    }
}
