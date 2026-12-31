package ci.butiki.commerce.shop;

import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode;
import java.time.Instant;

/** Où en est la fermeture d'une boutique, pour son propriétaire. */
record ClosureResponse(
        @Schema(requiredMode = RequiredMode.REQUIRED) Instant closedAt,

        @Schema(
                requiredMode = RequiredMode.REQUIRED,
                description = "Au plus tôt : identité du vendeur, médias et identité des clients effacés")
        Instant purgeAt,

        @Schema(requiredMode = RequiredMode.REQUIRED, description = "L'argent est soldé et le compte de paiement fermé")
        boolean paymentsSettled,

        @Schema(requiredMode = RequiredMode.REQUIRED, description = "Les données d'identité sont effacées")
        boolean purged) {}
