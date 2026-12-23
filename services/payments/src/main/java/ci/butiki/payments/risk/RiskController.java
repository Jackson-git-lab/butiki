package ci.butiki.payments.risk;

import ci.butiki.payments.secrets.NumberFingerprint;
import ci.butiki.security.RecentAuth;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Dossiers de risque, pour l'équipe Butiki. Joignable seulement depuis les adresses autorisées de la passerelle ; le
 * service revérifie le rôle et la validation en deux étapes du jeton (ADR 0025).
 */
@RestController
@Tag(name = "Risque")
@RequestMapping("/admin/risk/cases")
class RiskController {

    static final int MAX_PAGE = 100;

    @Schema(name = "RiskNoteRequest")
    record NoteRequest(String text) {}

    /** @param extendHours EXTEND_HOLD seulement : durée de la prolongation en heures, sinon celle de la retenue automatique */
    @Schema(name = "RiskDecisionRequest")
    record DecisionRequest(RiskCases.Decision decision, String reason, Integer extendHours) {}

    private final RiskCases cases;
    private final NumberFingerprint fingerprint;

    RiskController(RiskCases cases, NumberFingerprint fingerprint) {
        this.cases = cases;
        this.fingerprint = fingerprint;
    }

    @GetMapping
    @PreAuthorize("@platformAccess.staff()")
    @Operation(
            summary = "Lister les dossiers de risque",
            description = "SUPPORT ou ADMIN. Du plus récemment modifié au plus ancien ; filtres facultatifs par statut"
                    + " (OPEN, FALSE_POSITIVE, CONFIRMED, CLOSED) et par palier (LOG, MERCHANT, REVIEW).")
    @ApiResponse(responseCode = "400", description = "risk.invalid-filter")
    @ApiResponse(responseCode = "403", description = "auth.forbidden")
    ResponseEntity<List<RiskCases.Summary>> list(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) RiskLevel level,
            @RequestParam(defaultValue = "50") int limit,
            @RequestParam(defaultValue = "0") int offset) {
        if (status != null
                && !List.of("OPEN", "FALSE_POSITIVE", "CONFIRMED", "CLOSED").contains(status)) {
            throw new RiskErrors.InvalidFilterException();
        }
        if (level == RiskLevel.NONE) {
            throw new RiskErrors.InvalidFilterException();
        }
        return noStore(cases.list(status, level, Math.clamp(limit, 1, MAX_PAGE), Math.max(offset, 0)));
    }

    @GetMapping("/{id}")
    @PreAuthorize("@platformAccess.staff()")
    @Operation(
            summary = "Voir un dossier",
            description = "SUPPORT ou ADMIN. Les règles déclenchées avec leurs compteurs, les notes et les décisions.")
    @ApiResponse(responseCode = "403", description = "auth.forbidden")
    @ApiResponse(responseCode = "404", description = "risk.case-not-found")
    ResponseEntity<RiskCases.Detail> get(@PathVariable UUID id) {
        return noStore(cases.detail(id).orElseThrow(RiskCases.NotFoundException::new));
    }

    @PostMapping("/{id}/notes")
    @PreAuthorize("@platformAccess.staff()")
    @Operation(
            summary = "Ajouter une note",
            description = "SUPPORT ou ADMIN. Une note ne se modifie ni ne se supprime. Pas de donnée personnelle dans"
                    + " le texte (3 à 500 caractères).")
    @ApiResponse(responseCode = "400", description = "risk.invalid-reason")
    @ApiResponse(responseCode = "403", description = "auth.forbidden")
    @ApiResponse(responseCode = "404", description = "risk.case-not-found")
    ResponseEntity<RiskCases.Detail> note(
            @PathVariable UUID id,
            @RequestBody NoteRequest body,
            @AuthenticationPrincipal Jwt jwt,
            HttpServletRequest request) {
        return noStore(cases.note(id, UUID.fromString(jwt.getSubject()), body.text(), ipHash(request)));
    }

    @PostMapping("/{id}/decision")
    @PreAuthorize("@platformAccess.admin()")
    @RecentAuth
    @Operation(
            summary = "Décider d'un dossier ouvert",
            description = "ADMIN seulement, avec une authentification de moins de 10 minutes. FALSE_POSITIVE ou"
                    + " CONFIRMED, avec un motif, pour trancher un dossier ouvert ; RELEASE_HOLD ou EXTEND_HOLD (extendHours"
                    + " facultatif) pour lever ou prolonger la retenue des reversements de la boutique, tant qu'elle"
                    + " court. Chaque décision écrit une ligne du journal en ajout seul (qui, quoi, motif, empreinte de"
                    + " l'adresse). Trancher un dossier ne retient ni ne libère aucun reversement.")
    @ApiResponse(responseCode = "400", description = "risk.invalid-reason, risk.invalid-extension")
    @ApiResponse(responseCode = "403", description = "auth.forbidden, auth.reauthentication-required")
    @ApiResponse(responseCode = "404", description = "risk.case-not-found")
    @ApiResponse(responseCode = "409", description = "risk.case-not-open, risk.no-hold")
    ResponseEntity<RiskCases.Detail> decide(
            @PathVariable UUID id,
            @RequestBody DecisionRequest body,
            @AuthenticationPrincipal Jwt jwt,
            HttpServletRequest request) {
        if (body.decision() == null) {
            throw new RiskErrors.InvalidFilterException();
        }
        return noStore(cases.decide(
                id,
                UUID.fromString(jwt.getSubject()),
                body.decision(),
                body.reason(),
                body.extendHours(),
                ipHash(request)));
    }

    /** Le service n'est joignable que par la passerelle, qui pose {@code X-Client-Ip} en écrasant toute valeur reçue. */
    private byte[] ipHash(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Client-Ip");
        String ip = forwarded == null || forwarded.isBlank() ? request.getRemoteAddr() : forwarded.strip();
        return ip == null || ip.isBlank() ? null : HexFormat.of().parseHex(fingerprint.of("ip:" + ip));
    }

    private static <T> ResponseEntity<T> noStore(T body) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
    }
}
