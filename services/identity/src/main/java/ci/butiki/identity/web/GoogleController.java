package ci.butiki.identity.web;

import ci.butiki.identity.google.GoogleProperties;
import ci.butiki.identity.google.GoogleRejectedException;
import ci.butiki.identity.google.GoogleSignIn;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.time.Duration;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * Connexion avec Google. Ce sont des navigations du navigateur, pas des appels d'API : les réponses sont des
 * redirections. En cas d'échec, on revient sur le site avec {@code ?auth_error=<code>}.
 */
@RestController
@RequestMapping("/auth/google")
@Tag(name = "Connexion avec Google")
class GoogleController {

    private final GoogleSignIn google;
    private final SignIns signIns;
    private final SessionCookies cookies;
    private final GoogleProperties properties;

    GoogleController(GoogleSignIn google, SignIns signIns, SessionCookies cookies, GoogleProperties properties) {
        this.google = google;
        this.signIns = signIns;
        this.cookies = cookies;
        this.properties = properties;
    }

    @GetMapping
    @Operation(
            summary = "Aller se connecter chez Google",
            description = "Redirige vers Google. redirect : page du site où revenir ensuite (chemin commençant par /).")
    ResponseEntity<Void> start(@RequestParam(name = "redirect", required = false) String redirect) {
        try {
            var started = google.start(redirect);
            var headers = new HttpHeaders();
            cookies.writeGoogleState(
                    headers, started.stateFingerprint(), properties.callbackPath(), properties.stateTtl());
            return ResponseEntity.status(HttpStatus.FOUND)
                    .headers(headers)
                    .location(started.location())
                    .cacheControl(CacheControl.noStore())
                    .build();
        } catch (GoogleRejectedException e) {
            return failed(e);
        }
    }

    @GetMapping("/callback")
    @Operation(
            summary = "Retour de Google",
            description = "Appelé par Google. Crée ou retrouve le compte, ouvre la session, pose les cookies, puis"
                    + " redirige vers la page demandée au départ.")
    ResponseEntity<Void> callback(
            @RequestParam(required = false) String code,
            @RequestParam(required = false) String state,
            @RequestParam(required = false) String error,
            @Parameter(hidden = true) @CookieValue(name = SessionCookies.GOOGLE_STATE, required = false)
                    String stateFingerprint,
            HttpServletRequest request) {
        ResponseEntity<Void> answer;
        try {
            var signedIn = google.complete(code, state, error, stateFingerprint);
            answer =
                    signIns.openAndRedirect(signedIn.accountId(), request, URI.create(signedIn.returnPath()), "google");
        } catch (GoogleRejectedException e) {
            answer = failed(e);
        }
        // Le cookie ne sert qu'à un retour, réussi ou non. Ajouté à la réponse construite : posé avant sur la
        // réponse servlet, il serait écrasé par les cookies de session.
        var headers = new HttpHeaders();
        headers.addAll(answer.getHeaders());
        cookies.writeGoogleState(headers, "", properties.callbackPath(), Duration.ZERO);
        return ResponseEntity.status(answer.getStatusCode()).headers(headers).build();
    }

    private static ResponseEntity<Void> failed(GoogleRejectedException e) {
        return found(UriComponentsBuilder.fromUriString(e.returnPath())
                .queryParam("auth_error", e.reason().code())
                .build()
                .toUri());
    }

    private static ResponseEntity<Void> found(URI location) {
        return ResponseEntity.status(HttpStatus.FOUND)
                .location(location)
                .cacheControl(CacheControl.noStore())
                .build();
    }
}
