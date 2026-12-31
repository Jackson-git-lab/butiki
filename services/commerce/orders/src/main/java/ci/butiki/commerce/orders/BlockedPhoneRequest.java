package ci.butiki.commerce.orders;

import io.swagger.v3.oas.annotations.media.Schema;

/** Numéro à bloquer, tel que saisi : espaces, points et préfixe « 00 » sont acceptés. */
public record BlockedPhoneRequest(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String phone) {}
