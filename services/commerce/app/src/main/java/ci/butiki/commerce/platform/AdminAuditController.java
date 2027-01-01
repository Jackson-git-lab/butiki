package ci.butiki.commerce.platform;

import ci.butiki.commerce.audit.AuditCursor;
import ci.butiki.commerce.audit.AuditEntry;
import ci.butiki.commerce.audit.AuditSource;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Journal de l'équipe, part de Commerce ; Paiements et Identité servent la leur. */
@RestController
@Tag(name = "Administration")
class AdminAuditController {

    static final int MAX_PAGE = 100;

    @Schema(name = "AuditPage")
    record AuditPage(
            @Schema(requiredMode = RequiredMode.REQUIRED, description = "Du plus récent au plus ancien")
            List<AuditEntry> items,

            @Schema(requiredMode = RequiredMode.REQUIRED) boolean hasMore) {}

    private final List<AuditSource> sources;

    AdminAuditController(List<AuditSource> sources) {
        this.sources = sources;
    }

    @GetMapping("/admin/audit")
    @PreAuthorize("@platformAccess.admin()")
    @Operation(
            summary = "Journal de Commerce",
            description = "ADMIN seulement. Modération, fermetures et vérifications des boutiques, décisions sur les"
                    + " signalements, offres, périodes saisies à la main et consultations de commandes. Pour la suite,"
                    + " before et beforeId reprennent la date et l'identifiant de la dernière ligne reçue.")
    @ApiResponse(responseCode = "200", description = "Une page du journal")
    @ApiResponse(responseCode = "403", description = "auth.forbidden")
    ResponseEntity<AuditPage> readCommerceAudit(
            @RequestParam(required = false) Instant before,
            @RequestParam(required = false) UUID beforeId,
            @RequestParam(defaultValue = "50") int limit) {
        int size = Math.clamp(limit, 1, MAX_PAGE);
        AuditCursor cursor = AuditCursor.of(before, beforeId);
        // Une ligne de plus que demandé, par journal, dit s'il en reste.
        List<AuditEntry> found = AuditEntry.newest(
                sources.stream()
                        .flatMap(source -> source.before(cursor, size + 1).stream())
                        .toList(),
                size + 1);
        boolean hasMore = found.size() > size;
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(new AuditPage(hasMore ? found.subList(0, size) : found, hasMore));
    }
}
