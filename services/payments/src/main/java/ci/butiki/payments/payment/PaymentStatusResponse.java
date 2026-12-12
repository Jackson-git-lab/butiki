package ci.butiki.payments.payment;

import io.swagger.v3.oas.annotations.media.Schema;
import java.net.URI;
import java.time.Instant;

/** Ce que la vitrine sait du paiement d'une commande ; aucun identifiant interne ni donnée personnelle. */
record PaymentStatusResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) PaymentStatus status,
        /** Page de paiement à ouvrir, seulement tant que le paiement est possible. */
        URI redirectUrl,
        /** Fin du délai de paiement. */
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant expiresAt,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long grossAmount,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long feeAmount,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String currency,
        /** Un nouvel essai peut être demandé. */
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean retryable) {}
