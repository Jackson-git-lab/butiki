package ci.butiki.commerce.audit;

import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode;
import java.time.Instant;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** Une ligne de journal : des identifiants internes et des codes, jamais de nom ni de contact. */
@Schema(name = "AuditEntry")
public record AuditEntry(
        @Schema(requiredMode = RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = RequiredMode.REQUIRED) Instant at,

        @Schema(requiredMode = RequiredMode.REQUIRED, description = "Journal d'origine")
        String source,

        @Schema(requiredMode = RequiredMode.REQUIRED) String action,

        @Schema(description = "Compte auteur ; absent si l'action vient du système")
        String actor,

        UUID shopId,

        @Schema(description = "Commande, produit ou offre visés")
        String target,

        @Schema(description = "Motif saisi") String reason) {

    /** Du plus récent au plus ancien ; à date égale, même ordre des identifiants que PostgreSQL. */
    static final Comparator<AuditEntry> NEWEST_FIRST = Comparator.comparing(AuditEntry::at)
            .thenComparing(entry -> entry.id().toString())
            .reversed();

    public static List<AuditEntry> newest(Collection<AuditEntry> entries, int limit) {
        return entries.stream().sorted(NEWEST_FIRST).limit(limit).toList();
    }
}
