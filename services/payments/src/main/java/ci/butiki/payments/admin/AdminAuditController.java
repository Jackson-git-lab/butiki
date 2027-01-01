package ci.butiki.payments.admin;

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

/** Journal de l'équipe, part de Paiements : dossiers de risque et transferts bloqués (ADR 0025). */
@RestController
@Tag(name = "Administration des paiements")
class AdminAuditController {

    static final int MAX_PAGE = 100;

    @Schema(name = "AuditEntry")
    record AuditEntry(
            @Schema(requiredMode = RequiredMode.REQUIRED) UUID id,
            @Schema(requiredMode = RequiredMode.REQUIRED) Instant at,

            @Schema(requiredMode = RequiredMode.REQUIRED, description = "Journal d'origine")
            String source,

            @Schema(requiredMode = RequiredMode.REQUIRED) String action,

            @Schema(description = "Compte auteur ; absent si l'action vient du système")
            String actor,

            UUID shopId,

            @Schema(description = "Dossier ou transfert visé")
            String target,

            @Schema(description = "Motif saisi") String reason) {}

    @Schema(name = "AuditPage")
    record AuditPage(
            @Schema(requiredMode = RequiredMode.REQUIRED, description = "Du plus récent au plus ancien")
            List<AuditEntry> items,

            @Schema(requiredMode = RequiredMode.REQUIRED) boolean hasMore) {}

    private final AdminAudit audit;

    AdminAuditController(AdminAudit audit) {
        this.audit = audit;
    }

    @GetMapping("/admin/payments/audit")
    @PreAuthorize("@platformAccess.admin()")
    @Operation(
            summary = "Journal de Paiements",
            description = "ADMIN seulement. Notes et décisions sur les dossiers de risque, décisions sur les"
                    + " transferts. Pour la suite, before et beforeId reprennent la date et l'identifiant de la"
                    + " dernière ligne reçue.")
    @ApiResponse(responseCode = "200", description = "Une page du journal")
    @ApiResponse(responseCode = "403", description = "auth.forbidden")
    ResponseEntity<AuditPage> readPaymentsAudit(
            @RequestParam(required = false) Instant before,
            @RequestParam(required = false) UUID beforeId,
            @RequestParam(defaultValue = "50") int limit) {
        int size = Math.clamp(limit, 1, MAX_PAGE);
        // Une ligne de plus que demandé dit s'il en reste.
        List<AuditEntry> found = audit.before(before, beforeId, size + 1);
        boolean hasMore = found.size() > size;
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(new AuditPage(hasMore ? found.subList(0, size) : found, hasMore));
    }
}
