package ci.butiki.jekosim;

import static ci.butiki.jekosim.SimState.map;

import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Routes appelées avec la clé entreprise du Service Provider. */
@RestController
@RequestMapping("/partner_api/service_providers")
class ServiceProviderController {

    private static final Map<String, List<String>> CITIES =
            Map.of("abidjan", List.of("cocody", "yopougon", "plateau"), "bouake", List.of("bouake-centre"));
    private static final Map<String, List<String>> ACTIVITIES =
            Map.of("retail", List.of("home_appliances", "clothing"), "food", List.of("restaurant", "grocery"));

    private final Auth auth;
    private final SimState state;
    private final SimProperties properties;

    ServiceProviderController(Auth auth, SimState state, SimProperties properties) {
        this.auth = auth;
        this.state = state;
        this.properties = properties;
    }

    record Owner(
            String phone,
            String firstName,
            String lastName,
            String sex,
            String birthDate,
            String birthPlace,
            String nationality,
            String countryOfResidence,
            String city,
            String municipality,
            String address) {}

    record Company(
            String name,
            String category,
            String categoryActivity,
            String address,
            String city,
            String municipality,
            Long estimatedRevenueLow,
            Long estimatedRevenueHigh) {}

    record Onboarding(Owner owner, Company business) {}

    record MerchantKey(String merchantBusinessId, String name) {}

    record FeeAssignment(String feeCatalogId) {}

    record ComplianceRequest(String type, String merchantBusinessId, String callbackUrl) {}

    record SubscriptionRequest(String merchantBusinessId, String url, String name, List<String> events) {}

    private static final List<String> EVENTS = List.of(
            "TRANSACTION_COMPLETED",
            "SERVICE_PROVIDER_LINK_REQUEST",
            "ESCROW_HELD",
            "ESCROW_RELEASED",
            "ESCROW_REFUNDED",
            "COMPLIANCE_VERIFICATION_COMPLETED");

    /** Un seul abonnement actif par marchand ; son secret n'est donné qu'à la création. */
    @PostMapping("/business_webhook_subscriptions")
    ResponseEntity<Map<String, Object>> subscribe(HttpServletRequest request, @RequestBody SubscriptionRequest body) {
        auth.partner(request);
        Check.present(body.merchantBusinessId(), "merchantBusinessId");
        Check.present(body.url(), "url");
        Check.httpsUrl(body.url(), "url");
        if (body.name() != null) {
            Check.length(body.name(), 0, 255, "name");
        }
        if (body.events() != null && !EVENTS.containsAll(body.events())) {
            throw ApiException.invalid("events", "Événement inconnu");
        }
        synchronized (state) {
            linked(body.merchantBusinessId());
            if (state.subscriptions.containsKey(body.merchantBusinessId())) {
                throw new ApiException(409, "max_webhook_subscriptions_reached", "Subscription already active");
            }
            var subscription = new SimState.Subscription(
                    SimState.id(),
                    body.merchantBusinessId(),
                    body.url(),
                    body.name(),
                    body.events(),
                    "whsec_" + UUID.randomUUID().toString().replace("-", ""),
                    SimState.now());
            state.subscriptions.put(subscription.businessId(), subscription);
            Map<String, Object> view = subscription.view();
            view.put("secret", subscription.secret());
            return ResponseEntity.status(HttpStatus.CREATED).body(view);
        }
    }

    @GetMapping("/business_webhook_subscriptions")
    List<Map<String, Object>> subscriptions(HttpServletRequest request, @RequestParam String merchantBusinessId) {
        auth.partner(request);
        synchronized (state) {
            linked(merchantBusinessId);
            var subscription = state.subscriptions.get(merchantBusinessId);
            return subscription == null ? List.of() : List.of(subscription.view());
        }
    }

    @DeleteMapping("/business_webhook_subscriptions/{id}")
    Map<String, Object> unsubscribe(
            HttpServletRequest request, @PathVariable String id, @RequestParam String merchantBusinessId) {
        auth.partner(request);
        synchronized (state) {
            linked(merchantBusinessId);
            var subscription = state.subscriptions.get(merchantBusinessId);
            if (subscription == null || !subscription.id().equals(id)) {
                throw new ApiException(404, "not_found", "Subscription not found");
            }
            state.subscriptions.remove(merchantBusinessId);
            return subscription.view();
        }
    }

    private void linked(String merchantBusinessId) {
        if (state.business(merchantBusinessId) == null) {
            throw ApiException.unauthorized();
        }
    }

    @GetMapping("/locations")
    List<Map<String, Object>> locations(HttpServletRequest request) {
        auth.partner(request);
        return reference(CITIES, "municipalities");
    }

    @GetMapping("/activities")
    List<Map<String, Object>> activities(HttpServletRequest request) {
        auth.partner(request);
        return reference(ACTIVITIES, "activities");
    }

    @PostMapping("/business_onboarding")
    ResponseEntity<Map<String, Object>> onboard(HttpServletRequest request, @RequestBody Onboarding body) {
        auth.partner(request);
        validate(body);
        String phone = body.owner().phone();
        synchronized (state) {
            if (phone.endsWith("0409")
                    || state.businesses.values().stream().anyMatch(b -> phone.equals(b.ownerPhone))) {
                throw new ApiException(409, "phone_already_in_use", "Phone already in use");
            }
            var business = new SimState.Business(body.business().name(), "Butiki", phone);
            state.businesses.put(business.id, business);
            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(map(
                            "business",
                            map(
                                    "id",
                                    business.id,
                                    "name",
                                    business.name,
                                    "reference",
                                    "BIZ-" + state.businesses.size()),
                            "serviceProviderMemberId",
                            SimState.id()));
        }
    }

    @PostMapping("/business_api_keys")
    ResponseEntity<Map<String, Object>> createKey(HttpServletRequest request, @RequestBody MerchantKey body) {
        auth.partner(request);
        Check.present(body.merchantBusinessId(), "merchantBusinessId");
        synchronized (state) {
            if (state.business(body.merchantBusinessId()) == null) {
                throw ApiException.forbidden();
            }
            var key = new SimState.ApiKey(SimState.id(), "sim_" + UUID.randomUUID(), body.merchantBusinessId());
            state.apiKeys.put(key.id(), key);
            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(map("id", key.id(), "name", body.name(), "businessId", key.businessId(), "key", key.key()));
        }
    }

    @PutMapping("/business_links/{businessId}/fee_catalog")
    Map<String, Object> assignFeeCatalog(
            HttpServletRequest request, @PathVariable String businessId, @RequestBody FeeAssignment body) {
        auth.partner(request);
        synchronized (state) {
            var business = state.business(businessId);
            if (business == null) {
                throw new ApiException(404, "not_linked", "Not linked");
            }
            if (!properties.feeCatalog().id().equals(body.feeCatalogId())) {
                throw new ApiException(404, "fee_catalog_not_found", "Fee catalog not found");
            }
            business.feeCatalogId = body.feeCatalogId();
            return map(
                    "id", SimState.id(),
                    "merchantBusinessId", businessId,
                    "serviceProviderFeeCatalogId", body.feeCatalogId());
        }
    }

    @PostMapping("/compliance_verifications")
    ResponseEntity<Map<String, Object>> startCompliance(
            HttpServletRequest request, @RequestBody ComplianceRequest body) {
        auth.partner(request);
        Check.oneOf(body.type(), "type", "kyc", "kyb");
        Check.present(body.merchantBusinessId(), "merchantBusinessId");
        if (body.callbackUrl() != null) {
            Check.httpsUrl(body.callbackUrl(), "callbackUrl");
        }
        synchronized (state) {
            var business = state.business(body.merchantBusinessId());
            if (business == null) {
                throw ApiException.unauthorized();
            }
            if ("kyb".equals(body.type()) && !business.kycSucceeded) {
                throw new ApiException(409, "kyc_required", "KYC required");
            }
            var open = state.compliances.values().stream()
                    .filter(c -> c.businessId.equals(business.id) && c.type.equals(body.type()))
                    .filter(c -> "pending".equals(c.status) || "submitted".equals(c.status))
                    .findFirst();
            if (open.isPresent()) {
                return ResponseEntity.ok(open.get().view(properties.publicUrl()));
            }
            var compliance = new SimState.Compliance();
            compliance.businessId = business.id;
            compliance.type = body.type();
            compliance.callbackUrl = body.callbackUrl();
            state.compliances.put(compliance.id, compliance);
            return ResponseEntity.status(HttpStatus.CREATED).body(compliance.view(properties.publicUrl()));
        }
    }

    @GetMapping("/compliance_verifications/{id}")
    Map<String, Object> compliance(HttpServletRequest request, @PathVariable String id) {
        auth.partner(request);
        synchronized (state) {
            var compliance = state.compliances.get(id);
            if (compliance == null) {
                throw new ApiException(404, "not_found", "Compliance verification not found");
            }
            return compliance.view(properties.publicUrl());
        }
    }

    private static void validate(Onboarding body) {
        Owner owner = Check.present(body.owner(), "owner");
        Company company = Check.present(body.business(), "business");
        Check.present(owner.phone(), "owner.phone");
        if (!owner.phone().matches("\\+[1-9]\\d{7,14}")) {
            throw ApiException.invalid("owner.phone", "Numéro au format international attendu");
        }
        Check.present(owner.firstName(), "owner.firstName");
        Check.present(owner.lastName(), "owner.lastName");
        Check.present(owner.sex(), "owner.sex");
        Check.present(owner.birthDate(), "owner.birthDate");
        Check.present(owner.birthPlace(), "owner.birthPlace");
        Check.present(owner.nationality(), "owner.nationality");
        Check.present(owner.countryOfResidence(), "owner.countryOfResidence");
        Check.present(owner.city(), "owner.city");
        Check.present(owner.municipality(), "owner.municipality");
        Check.present(owner.address(), "owner.address");
        Check.present(company.name(), "business.name");
        Check.present(company.address(), "business.address");
        checkPair(ACTIVITIES, company.category(), company.categoryActivity(), "business.categoryActivity");
        checkPair(CITIES, company.city(), company.municipality(), "business.municipality");
        Check.present(company.estimatedRevenueLow(), "business.estimatedRevenueLow");
        Check.present(company.estimatedRevenueHigh(), "business.estimatedRevenueHigh");
        if (company.estimatedRevenueHigh() < company.estimatedRevenueLow()) {
            throw ApiException.invalid("business.estimatedRevenueHigh", "Fourchette inversée");
        }
    }

    private static void checkPair(Map<String, List<String>> reference, String group, String item, String field) {
        if (group == null
                || item == null
                || !reference.getOrDefault(group, List.of()).contains(item)) {
            throw ApiException.invalid(field, "Identifiant absent des données de référence");
        }
    }

    private static List<Map<String, Object>> reference(Map<String, List<String>> data, String children) {
        return data.keySet().stream()
                .sorted()
                .map(group -> map(
                        "id",
                        group,
                        "name",
                        group,
                        children,
                        data.get(group).stream()
                                .map(item -> map("id", item, "name", item))
                                .toList()))
                .toList();
    }
}
