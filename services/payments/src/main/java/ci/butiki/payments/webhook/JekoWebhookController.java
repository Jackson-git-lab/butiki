package ci.butiki.payments.webhook;

import ci.butiki.payments.account.MerchantKeys;
import ci.butiki.payments.account.PlatformAccounts;
import ci.butiki.payments.jeko.JekoWebhooks;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Réception des webhooks de Jèko, à l'adresse abonnée pour chaque marchand. La signature est vérifiée avec son secret
 * avant tout ; rien n'est gardé sinon. La réponse part sans attendre le traitement.
 */
@RestController
@Tag(name = "Webhooks")
class JekoWebhookController {

    private static final Logger LOG = LoggerFactory.getLogger(JekoWebhookController.class);
    private static final int MAX_BODY = 64 * 1024;
    private static final int MAX_EVENT = 100;

    private final MerchantKeys merchants;
    private final PlatformAccounts platform;
    private final JekoWebhooks webhooks;
    private final WebhookInbox inbox;
    private final JsonMapper json;

    JekoWebhookController(
            MerchantKeys merchants,
            PlatformAccounts platform,
            JekoWebhooks webhooks,
            WebhookInbox inbox,
            JsonMapper json) {
        this.merchants = merchants;
        this.platform = platform;
        this.webhooks = webhooks;
        this.inbox = inbox;
        this.json = json;
    }

    @PostMapping("/webhooks/jeko/{shopId}")
    @Operation(summary = "Recevoir un webhook de Jèko", description = "Authentifié par l'en-tête Jeko-Signature.")
    @ApiResponse(responseCode = "200", description = "Reçu, ou déjà reçu")
    @ApiResponse(responseCode = "400", description = "Corps illisible")
    @ApiResponse(responseCode = "401", description = "Signature refusée ou boutique inconnue")
    @ApiResponse(responseCode = "413", description = "Corps de plus de 64 Ko")
    ResponseEntity<Void> receive(
            @PathVariable UUID shopId,
            @RequestHeader(name = "Jeko-Signature", required = false) String signature,
            @RequestHeader(name = "Jeko-Event", defaultValue = "") String event,
            HttpServletRequest request)
            throws IOException {
        String secret = merchants.webhookSecret(shopId).orElse(null);
        return accept(shopId, secret, "la boutique " + shopId, signature, event, request);
    }

    @PostMapping("/webhooks/jeko/platform/{country}")
    @Operation(
            summary = "Recevoir un webhook du compte Jèko de Butiki",
            description = "Abonnements des commerçants. Authentifié par l'en-tête Jeko-Signature.")
    @ApiResponse(responseCode = "200", description = "Reçu, ou déjà reçu")
    @ApiResponse(responseCode = "400", description = "Corps illisible")
    @ApiResponse(responseCode = "401", description = "Signature refusée ou pays sans compte")
    @ApiResponse(responseCode = "413", description = "Corps de plus de 64 Ko")
    ResponseEntity<Void> receivePlatform(
            @PathVariable String country,
            @RequestHeader(name = "Jeko-Signature", required = false) String signature,
            @RequestHeader(name = "Jeko-Event", defaultValue = "") String event,
            HttpServletRequest request)
            throws IOException {
        String secret = platform.webhookSecret(country).orElse(null);
        // Aucune boutique : le traitement retrouve le paiement par sa référence.
        String origin = "le pays " + (country.matches("[A-Z]{2}") ? country : "?");
        return accept(PlatformAccounts.INBOX_SHOP, secret, origin, signature, event, request);
    }

    private ResponseEntity<Void> accept(
            UUID inboxShop, String secret, String origin, String signature, String event, HttpServletRequest request)
            throws IOException {
        // Les octets reçus, tels quels : c'est eux qui sont signés.
        byte[] body = request.getInputStream().readNBytes(MAX_BODY + 1);
        if (body.length > MAX_BODY) {
            return ResponseEntity.status(HttpStatus.CONTENT_TOO_LARGE).build();
        }
        if (!webhooks.verify(body, signature, secret)) {
            LOG.warn("Webhook refusé pour {}", origin);
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        String content = new String(body, StandardCharsets.UTF_8);
        if (!isObject(content)) {
            return ResponseEntity.badRequest().build();
        }
        inbox.add(inboxShop, event.length() > MAX_EVENT ? event.substring(0, MAX_EVENT) : event, sha256(body), content);
        return ResponseEntity.ok().build();
    }

    private boolean isObject(String content) {
        try {
            return json.readTree(content).isObject();
        } catch (JacksonException e) {
            return false;
        }
    }

    /** L'en-tête d'événement n'est pas signé : seul le corps distingue deux webhooks. */
    private static String sha256(byte[] body) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(body));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 indisponible", e);
        }
    }
}
