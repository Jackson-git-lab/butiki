package ci.butiki.commerce.orders;

import ci.butiki.security.StaffAccess;
import ci.butiki.security.StaffPermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** Audience des offres par SMS, pour l'écran Messages ; l'accès à {@code /shops/{shopId}/…} est vérifié en amont. */
@RestController
@Tag(name = "Messages")
class SmsSubscribersController {

    record SmsSubscribers(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long count) {}

    private final ShopCustomerRepository customers;

    SmsSubscribersController(ShopCustomerRepository customers) {
        this.customers = customers;
    }

    @StaffAccess(StaffPermission.CUSTOMERS)
    @GetMapping("/shops/{shopId}/sms-subscribers")
    @Operation(summary = "Compter les clients qui ont accepté les offres par SMS")
    @Transactional(readOnly = true)
    public SmsSubscribers countSmsSubscribers(@PathVariable UUID shopId) {
        return new SmsSubscribers(customers.countBySmsMarketingConsentTrue());
    }
}
