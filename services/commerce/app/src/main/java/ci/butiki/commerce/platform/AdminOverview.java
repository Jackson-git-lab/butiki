package ci.butiki.commerce.platform;

import ci.butiki.commerce.orders.OrderFigures.OrderVolume;
import ci.butiki.commerce.shop.ShopFigures.ShopCount;
import ci.butiki.commerce.subscriptions.SubscriptionFigures.SubscriptionCount;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode;
import java.time.Instant;
import java.util.List;

@Schema(name = "AdminOverview")
record AdminOverview(
        @Schema(requiredMode = RequiredMode.REQUIRED, description = "Date du calcul")
        Instant generatedAt,

        @Schema(requiredMode = RequiredMode.REQUIRED) List<ShopCount> shops,

        @Schema(requiredMode = RequiredMode.REQUIRED, description = "Sur les 30 derniers jours, par devise")
        List<OrderVolume> orders,

        @Schema(requiredMode = RequiredMode.REQUIRED) List<SubscriptionCount> subscriptions,

        @Schema(requiredMode = RequiredMode.REQUIRED, description = "Noms de vendeur à confirmer")
        long verificationsToReview,

        @Schema(requiredMode = RequiredMode.REQUIRED, description = "Signalements à traiter")
        long openReports) {}
