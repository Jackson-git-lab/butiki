package ci.butiki.commerce.orders;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Ce que le commerçant corrige sur la fiche : le nom et l'adresse e-mail. Remplace les deux valeurs ; null les efface
 * (un client garde toujours au moins son téléphone ou son e-mail).
 */
public record CustomerRequest(
        @Schema(maxLength = 120) String name,
        @Schema(format = "email", maxLength = 254) String email) {}
