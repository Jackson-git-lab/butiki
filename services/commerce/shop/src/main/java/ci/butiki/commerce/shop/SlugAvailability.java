package ci.butiki.commerce.shop;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * @param reason {@code null} si l'adresse est libre
 */
record SlugAvailability(String slug, boolean available, Reason reason) {

    @Schema(enumAsRef = true)
    enum Reason {
        INVALID,
        RESERVED,
        TAKEN
    }
}
