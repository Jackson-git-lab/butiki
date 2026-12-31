package ci.butiki.commerce.shop;

import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode;

/** @param name nom de la boutique, retapé par le propriétaire */
record ClosureRequest(
        @Schema(requiredMode = RequiredMode.REQUIRED, description = "Nom exact de la boutique")
        String name) {}
