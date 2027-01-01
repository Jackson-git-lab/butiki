package ci.butiki.commerce.shop;

import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Un domaine, avec l'enregistrement TXT à créer et l'état du dernier contrôle. */
record CustomDomainResponse(
        @Schema(requiredMode = RequiredMode.REQUIRED) UUID id,

        @Schema(requiredMode = RequiredMode.REQUIRED) String host,

        @Schema(requiredMode = RequiredMode.REQUIRED, description = "Adresse canonique de la boutique")
        boolean primary,

        @Schema(requiredMode = RequiredMode.REQUIRED) CustomDomainStatus status,

        @Schema(requiredMode = RequiredMode.REQUIRED) String txtName,

        @Schema(requiredMode = RequiredMode.REQUIRED) String txtValue,

        @Schema(description = "Propriété prouvée au dernier contrôle ; absent s'il n'y en a pas eu")
        Boolean ownershipVerified,

        @Schema(description = "Adresse correcte au dernier contrôle ; absent s'il n'y en a pas eu")
        Boolean routingVerified,

        @Schema(requiredMode = RequiredMode.REQUIRED) List<DomainProblem> problems,

        Instant lastCheckedAt,

        @Schema(description = "Domaine en échec : date de désactivation")
        Instant disabledFrom) {

    static CustomDomainResponse of(CustomDomain domain, boolean primary) {
        boolean known =
                domain.lastCheckedAt() != null && !domain.problems().contains(DomainProblem.RESOLVER_UNAVAILABLE);
        return new CustomDomainResponse(
                domain.id(),
                domain.host(),
                primary,
                domain.status(),
                DomainCheck.TXT_PREFIX + domain.host(),
                DomainCheck.TXT_VALUE + domain.token(),
                known ? domain.problems().stream().noneMatch(DomainProblem::ownership) : null,
                known ? domain.problems().stream().noneMatch(DomainProblem::routing) : null,
                domain.problems(),
                domain.lastCheckedAt(),
                domain.failingSince() == null ? null : domain.failingSince().plus(CustomDomains.GRACE));
    }
}
