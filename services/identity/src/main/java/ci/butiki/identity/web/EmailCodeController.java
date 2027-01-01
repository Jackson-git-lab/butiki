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
@RequestMapping("/auth/email")
@Tag(name = "Connexion par e-mail")
class EmailCodeController {

    record EmailCodeRequest(@NotBlank @Size(max = 254) String email) {}

    record EmailCodeRequested(long expiresInSeconds, long resendInSeconds) {}

    record EmailCodeVerification(
            @NotBlank @Size(max = 254) String email,

            @NotBlank @Pattern(regexp = "\\d{6}", message = "doit contenir 6 chiffres")
            String code,

            @Schema(description = "STOREFRONT : session d'acheteur, sans aucun droit de boutique ni d'équipe")
            Scope scope) {}

    private final OtpService otp;
    private final SignIns signIns;

    EmailCodeController(OtpService otp, SignIns signIns) {
        this.otp = otp;
        this.signIns = signIns;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(
            summary = "Envoyer un code par e-mail",
            description = "Même réponse que l'adresse ait un compte ou non. Adresses jetables refusées"
                    + " (email.disposable). 429 avec Retry-After si trop de demandes.")
    EmailCodeRequested request(@Valid @RequestBody EmailCodeRequest body, HttpServletRequest request, Locale locale) {
        var sent = otp.requestCode(Channel.EMAIL, body.email(), ClientIp.of(request), locale);
        return new EmailCodeRequested(
                sent.expiresIn().toSeconds(), sent.resendIn().toSeconds());
    }

    @PostMapping("/verify")
    @Operation(
            summary = "Vérifier le code reçu par e-mail",
            description = "Crée le compte à la première connexion (adresse vérifiée), ouvre une session et pose les"
                    + " cookies butiki_access et butiki_refresh. 5 codes faux bloquent l'adresse 15 minutes, puis de"
                    + " plus en plus longtemps.")
    ResponseEntity<SignedIn> verify(@Valid @RequestBody EmailCodeVerification body, HttpServletRequest request) {
        return signIns.open(
                otp.verifyCode(Channel.EMAIL, body.email(), body.code(), ClientIp.of(request)),
                request,
                "email",
                body.scope());
    }
}
