package ci.butiki.commerce.orders;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Duration;
import java.util.Optional;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * Suivi d'une commande par son lien, sans connexion. Sous {@code /public} comme le reste de la vitrine : ouvert, sans
 * lecture du jeton d'accès, et déjà routé par la passerelle qui limite le débit par adresse IP.
 */
@RestController
@Tag(name = "Vitrine")
class PublicTrackingController {

    static final String CLIENT_IP = "X-Client-Ip";

    private final OrderTracking tracking;
    private final TrackingRateLimiter limiter;

    PublicTrackingController(OrderTracking tracking, TrackingRateLimiter limiter) {
        this.tracking = tracking;
        this.limiter = limiter;
    }

    @GetMapping("/public/tracking/{token}")
    @Operation(
            summary = "Suivre une commande",
            description =
                    "Avancement de la commande dont le lien de suivi contient ce jeton : numéro, statut, historique,"
                            + " boutique, articles, total et mode de livraison. Aucune donnée personnelle du client."
                            + " Un jeton inconnu et un jeton malformé reçoivent la même réponse 404.")
    @ApiResponse(responseCode = "200", description = "L'avancement de la commande")
    @ApiResponse(responseCode = "404", description = "Jeton inconnu ou malformé")
    @ApiResponse(
            responseCode = "429",
            description =
                    "tracking.too-many : trop de jetons inconnus depuis cette adresse, réessayer après Retry-After")
    ResponseEntity<TrackingView> track(
            @Parameter(
                            description =
                                    "Jeton du lien de suivi (43 caractères, base64url) ou code court reçu par message (12)")
                    @PathVariable
                    String token,
            HttpServletRequest request) {
        String ip = clientIp(request);
        Optional<Duration> blocked = limiter.blocked(ip);
        if (blocked.isPresent()) {
            ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.TOO_MANY_REQUESTS);
            problem.setTitle("Trop de recherches");
            problem.setProperty("code", "tracking.too-many");
            var tooMany = new ErrorResponseException(HttpStatus.TOO_MANY_REQUESTS, problem, null);
            tooMany.getHeaders()
                    .set(HttpHeaders.RETRY_AFTER, Long.toString(blocked.get().toSeconds()));
            tooMany.getHeaders().setCacheControl(CacheControl.noStore());
            throw tooMany;
        }
        Optional<TrackingView> view = tracking.find(token);
        if (view.isEmpty()) {
            limiter.miss(ip);
            return ResponseEntity.notFound().build();
        }
        // Jamais en cache partagé : l'adresse du lien est un secret.
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(view.get());
    }

    /** Le service n'est joignable que par la passerelle, qui écrase {@code X-Client-Ip} ; sinon, la connexion. */
    static String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader(CLIENT_IP);
        return forwarded == null || forwarded.isBlank() ? request.getRemoteAddr() : forwarded.strip();
    }
}
