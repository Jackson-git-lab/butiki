package ci.butiki.commerce.shop;

import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode;

/** Pour la vitrine : la boutique d'un domaine et son adresse canonique. */
record PublicDomainResponse(
        @Schema(requiredMode = RequiredMode.REQUIRED) String slug,

        @Schema(description = "Domaine principal ; absent : la vitrine renvoie vers le sous-domaine")
        String primaryHost) {}
