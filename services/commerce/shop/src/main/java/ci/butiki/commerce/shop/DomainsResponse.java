package ci.butiki.commerce.shop;

import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode;
import java.util.List;

/** Les domaines d'une boutique et ce qu'il faut pointer. */
record DomainsResponse(
        @Schema(requiredMode = RequiredMode.REQUIRED, description = "L'offre comprend un domaine personnalisé")
        boolean available,

        @Schema(requiredMode = RequiredMode.REQUIRED, description = "Cible du CNAME")
        String cnameTarget,

        @Schema(requiredMode = RequiredMode.REQUIRED, description = "Adresses A et AAAA d'un domaine sans CNAME")
        List<String> addresses,

        @Schema(requiredMode = RequiredMode.REQUIRED) List<CustomDomainResponse> domains) {}
