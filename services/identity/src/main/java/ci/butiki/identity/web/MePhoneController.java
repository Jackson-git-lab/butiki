package ci.butiki.identity.web;

import ci.butiki.identity.mfa.MfaService;
import ci.butiki.identity.otp.Channel;
import ci.butiki.identity.otp.OtpService;
import ci.butiki.identity.token.AccessTokens;
import ci.butiki.security.RecentAuth;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Locale;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Numéro de téléphone d'un compte : il permet de se connecter et reçoit les alertes. Le changer demande une
 * authentification de moins de 10 minutes, sinon une session volée suffirait à s'approprier le compte.
 */
@RestController
@RequestMapping("/me/phone")
@Tag(name = "Session")
class MePhoneController {

    record PhoneRequest(@NotBlank @Size(max = 32) String phone) {}

    record PhoneRequested(long expiresInSeconds, long resendInSeconds) {}

    record PhoneVerification(
            @NotBlank @Size(max = 32) String phone,

            @NotBlank @Pattern(regexp = "\\d{6}", message = "doit contenir 6 chiffres")
            String code) {}

    private final OtpService otp;
    private final MfaService mfa;

    MePhoneController(OtpService otp, MfaService mfa) {
        this.otp = otp;
        this.mfa = mfa;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    @PreAuthorize("hasRole('CUSTOMER')")
    @RecentAuth
    @Operation(
            summary = "Envoyer un code au numéro à ajouter",
            description = "Mêmes limites que /auth/otp. Authentification de moins de 10 minutes.")
    @ApiResponse(responseCode = "202", description = "Accepted", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "403", description = "auth.reauthentication-required ou mfa.required")
    PhoneRequested requestPhoneCode(
            @Valid @RequestBody PhoneRequest body,
            @AuthenticationPrincipal Jwt jwt,
            HttpServletRequest request,
            Locale locale) {
        mfa.requireVerified(UUID.fromString(jwt.getSubject()), jwt.getClaimAsStringList("amr"));
        var sent = otp.requestCode(Channel.SMS, body.phone(), ClientIp.of(request), locale);
        return new PhoneRequested(sent.expiresIn().toSeconds(), sent.resendIn().toSeconds());
    }

    @PostMapping("/verify")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('CUSTOMER')")
    @RecentAuth
    @Operation(
            summary = "Vérifier le code et lier le numéro au compte",
            description = "409 phone.taken si le numéro appartient déjà à un autre compte. Authentification de moins de"
                    + " 10 minutes. Si le numéro change, les autres sessions sont fermées et le titulaire est prévenu.")
    @ApiResponse(responseCode = "204", description = "No Content")
    @ApiResponse(responseCode = "403", description = "auth.reauthentication-required ou mfa.required")
    void verifyPhone(
            @Valid @RequestBody PhoneVerification body, @AuthenticationPrincipal Jwt jwt, HttpServletRequest request) {
        mfa.requireVerified(UUID.fromString(jwt.getSubject()), jwt.getClaimAsStringList("amr"));
        String sessionId = jwt.getClaimAsString(AccessTokens.SESSION_ID);
        otp.verifyPhoneForAccount(
                UUID.fromString(jwt.getSubject()),
                sessionId == null ? null : UUID.fromString(sessionId),
                body.phone(),
                body.code(),
                ClientIp.of(request));
    }
}
