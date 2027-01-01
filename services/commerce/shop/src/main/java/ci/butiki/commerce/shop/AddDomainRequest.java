package ci.butiki.commerce.shop;

import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode;

record AddDomainRequest(
        @Schema(requiredMode = RequiredMode.REQUIRED, description = "Domaine acheté par le commerçant")
        String host) {}
