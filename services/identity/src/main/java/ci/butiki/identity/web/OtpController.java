package ci.butiki.identity.web;

import ci.butiki.identity.otp.Channel;
import ci.butiki.identity.otp.OtpService;
import ci.butiki.identity.session.Session.Scope;
import ci.butiki.identity.web.SignIns.SignedIn;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/auth/otp")
@Tag(name = "Connexion par SMS")
class OtpController {

    record OtpRequest(@NotBlank @Size(max = 32) String phone) {}

    record OtpRequested(long expiresInSeconds, long resendInSeconds) {}

    record OtpVerification(
            @NotBlank @Size(max = 32) String phone,

            @NotBlank @Pattern(regexp = "\\d{6}", message = "doit contenir 6 chiffres")
            String code,

            @Schema(description = "STOREFRONT : session d'acheteur, sans aucun droit de boutique ni d'équipe")
            Scope scope) {}

    private final OtpService otp;
    private final SignIns signIns;

    OtpController(OtpService otp, SignIns signIns) {
        this.otp = otp;
        this.signIns = signIns;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(
            summary = "Envoyer un code par SMS",
            description = "Même réponse que le numéro ait un compte ou non. 429 avec Retry-After si trop de demandes.")
    OtpRequested request(@Valid @RequestBody OtpRequest body, HttpServletRequest request, Locale locale) {
        var sent = otp.requestCode(Channel.SMS, body.phone(), ClientIp.of(request), locale);
        return new OtpRequested(sent.expiresIn().toSeconds(), sent.resendIn().toSeconds());
    }

    @PostMapping("/verify")
    @Operation(
            summary = "Vérifier le code",
            description = "Crée le compte à la première connexion, ouvre une session et pose les cookies"
                    + " butiki_access et butiki_refresh. 5 codes faux bloquent le numéro 15 minutes, puis de plus"
                    + " en plus longtemps.")
    ResponseEntity<SignedIn> verify(@Valid @RequestBody OtpVerification body, HttpServletRequest request) {
        return signIns.open(
                otp.verifyCode(Channel.SMS, body.phone(), body.code(), ClientIp.of(request)),
                request,
                "sms",
                body.scope());
    }
}
