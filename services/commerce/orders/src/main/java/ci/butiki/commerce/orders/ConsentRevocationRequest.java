package ci.butiki.commerce.orders;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Consentements marketing à retirer. Seul le client donne son consentement (à la commande) : le commerçant ne peut
 * que le retirer, donc {@code true} est refusé. Un canal absent ne change pas.
 */
public record ConsentRevocationRequest(
        @Schema(description = "false : retirer le consentement SMS")
        Boolean sms,

        @Schema(description = "false : retirer le consentement e-mail")
        Boolean email) {}
