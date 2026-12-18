package ci.butiki.commerce.subscriptions;

import ci.butiki.commerce.subscriptions.SubscriptionRejectedException.Reason;
import ci.butiki.commerce.tenancy.Country;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Abonnement")
class PublicPlanController {

    private final Plans plans;
    private final Subscriptions subscriptions;
    private final Clock clock;

    PublicPlanController(Plans plans, Subscriptions subscriptions, Clock clock) {
        this.plans = plans;
        this.subscriptions = subscriptions;
        this.clock = clock;
    }

    @GetMapping("/public/plans")
    @Operation(
            summary = "Offres et prix d'un pays",
            description = "Prix dans la devise du pays, sans conversion. available vaut false pour une offre sans prix"
                    + " dans cette devise ; les frais ne sont donnés que si le pays peut payer en ligne.")
    @ApiResponse(responseCode = "200", description = "Les offres proposées")
    @ApiResponse(responseCode = "400", description = "plans.country-invalid")
    List<PublicPlan> plans(@RequestParam String country) {
        Country shopCountry;
        try {
            shopCountry = Country.of(country == null ? null : country.toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException unknown) {
            throw new SubscriptionRejectedException(Reason.INVALID_COUNTRY);
        }
        String currency = shopCountry.currency().getCurrencyCode();
        return plans.active().stream()
                .map(plan -> {
                    Optional<Long> price = plans.price(plan.code(), currency, clock.instant());
                    var quote = subscriptions.quote(plan.code(), shopCountry);
                    return new PublicPlan(
                            plan.code(),
                            plan.name(),
                            plan.maxProducts(),
                            plan.maxStaff(),
                            plan.periodMonths(),
                            price.isPresent(),
                            currency,
                            price.orElse(null),
                            quote.map(q -> q.charge().feeAmount()).orElse(null),
                            quote.map(q -> q.charge().payableAmount()).orElse(null));
                })
                .toList();
    }
}
