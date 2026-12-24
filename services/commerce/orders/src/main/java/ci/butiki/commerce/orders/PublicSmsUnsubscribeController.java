package ci.butiki.commerce.orders;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.Optional;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Lien « STOP » des offres par SMS, sans connexion. La lecture ne change rien : les aperçus de liens des téléphones
 * ne doivent pas désabonner à la place du client.
 */
@RestController
@RequestMapping("/public/shops/{slug}/sms-subscription/{token}")
@Tag(name = "Vitrine")
class PublicSmsUnsubscribeController {

    private final SmsUnsubscribe unsubscribe;

    PublicSmsUnsubscribeController(SmsUnsubscribe unsubscribe) {
        this.unsubscribe = unsubscribe;
    }

    @GetMapping
    @Operation(summary = "Lire l'accord aux offres par SMS", description = "Aucune donnée personnelle.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "404", description = "Lien inconnu ou falsifié")
    ResponseEntity<SmsUnsubscribe.SmsSubscription> getSmsSubscription(
            @PathVariable String slug, @PathVariable String token) {
        return respond(unsubscribe.status(slug, token));
    }

    @PostMapping("/stop")
    @Operation(summary = "Ne plus recevoir les offres par SMS", description = "Retire l'accord ; sûr à répéter.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "404", description = "Lien inconnu ou falsifié")
    ResponseEntity<SmsUnsubscribe.SmsSubscription> stopSmsOffers(
            @PathVariable String slug, @PathVariable String token) {
        return respond(unsubscribe.unsubscribe(slug, token));
    }

    private static ResponseEntity<SmsUnsubscribe.SmsSubscription> respond(
            Optional<SmsUnsubscribe.SmsSubscription> status) {
        return status.map(found ->
                        ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(found))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
