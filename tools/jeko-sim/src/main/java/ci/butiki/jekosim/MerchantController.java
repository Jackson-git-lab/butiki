package ci.butiki.jekosim;

import static ci.butiki.jekosim.SimState.map;

import jakarta.servlet.http.HttpServletRequest;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Routes d'argent, appelées avec la clé plateforme d'un marchand. */
@RestController
@RequestMapping("/partner_api")
class MerchantController {

    private static final String[] METHODS = {"wave", "orange", "mtn", "moov", "djamo"};
    private static final long MAX_CENTS = 200_000_000L;

    private final Auth auth;
    private final SimState state;
    private final SimProperties properties;
    private final Operations operations;

    MerchantController(Auth auth, SimState state, SimProperties properties, Operations operations) {
        this.auth = auth;
        this.state = state;
        this.properties = properties;
        this.operations = operations;
    }

    record NewPaymentRequest(
            String storeId, Long amountCents, String currency, String reference, PaymentDetails paymentDetails) {}

    record PaymentDetails(String type, PaymentData data) {}

    record PaymentData(String paymentMethod, String successUrl, String errorUrl) {}

    record NewContact(String name, String paymentMethod, Map<String, String> identifier) {}

    record NewTransfer(
            String storeId,
            String contactId,
            Long amountCents,
            String currency,
            String description,
            String reference) {}

    @GetMapping("/stores")
    List<Map<String, Object>> stores(HttpServletRequest request) {
        var business = auth.merchant(request);
        return List.of(map("id", business.storeId, "name", business.storeName));
    }

    @GetMapping("/stores/{storeId}/balance")
    Money balance(HttpServletRequest request, @PathVariable String storeId) {
        var business = auth.merchant(request);
        ownStore(business, storeId);
        synchronized (state) {
            return Money.xof(business.balance);
        }
    }

    @PostMapping("/payment_requests")
    Map<String, Object> createPaymentRequest(HttpServletRequest request, @RequestBody NewPaymentRequest body) {
        var business = auth.merchant(request);
        ownStore(business, body.storeId());
        long amount = Check.present(body.amountCents(), "amountCents");
        if (amount < 100 || amount % 100 != 0 || amount > MAX_CENTS) {
            throw ApiException.invalid("amountCents", "Multiple de 100, de 100 à " + MAX_CENTS);
        }
        Check.oneOf(body.currency(), "currency", "XOF");
        Check.length(body.reference(), 5, 100, "reference");
        PaymentDetails details = Check.present(body.paymentDetails(), "paymentDetails");
        Check.oneOf(details.type(), "paymentDetails.type", "redirect");
        PaymentData data = Check.present(details.data(), "paymentDetails.data");
        Check.oneOf(data.paymentMethod(), "paymentDetails.data.paymentMethod", METHODS);
        Check.httpsUrl(data.successUrl(), "paymentDetails.data.successUrl");
        Check.httpsUrl(data.errorUrl(), "paymentDetails.data.errorUrl");

        synchronized (state) {
            if (state.paymentRequests.values().stream()
                    .anyMatch(p -> p.businessId.equals(business.id) && p.reference.equals(body.reference()))) {
                throw new ApiException(
                        409,
                        "payment_request_exists_with_reference",
                        "Une demande de paiement avec cette référence existe déjà");
            }
            var payment = new SimState.PaymentRequest();
            payment.businessId = business.id;
            payment.storeId = business.storeId;
            payment.reference = body.reference();
            payment.paymentMethod = data.paymentMethod();
            payment.amountCents = amount;
            payment.feeBps = business.feeCatalogId == null
                    ? properties.defaultFeeBps()
                    : properties.feeCatalog().cashInBps();
            payment.successUrl = data.successUrl();
            payment.errorUrl = data.errorUrl();
            state.paymentRequests.put(payment.id, payment);

            Map<String, Object> view = view(payment);
            view.put("redirectUrl", properties.publicUrl() + "/sim/pay/" + payment.id);
            return view;
        }
    }

    @GetMapping("/payment_requests/{id}")
    ResponseEntity<Map<String, Object>> paymentRequest(HttpServletRequest request, @PathVariable String id) {
        var business = auth.merchant(request);
        synchronized (state) {
            var payment = state.paymentRequests.get(id);
            if (payment == null || !payment.businessId.equals(business.id)) {
                throw new ApiException(404, "payment_request_not_found", "Payment request not found");
            }
            var response = ResponseEntity.ok();
            if ("pending".equals(payment.status)) {
                response.header("Retry-After", "60");
            }
            return response.body(view(payment));
        }
    }

    @PostMapping("/contacts")
    Map<String, Object> createContact(HttpServletRequest request, @RequestBody NewContact body) {
        var business = auth.merchant(request);
        Check.length(body.name(), 1, 255, "name");
        Check.oneOf(body.paymentMethod(), "paymentMethod", METHODS);
        String number = Check.present(body.identifier(), "identifier").get("number");
        if (number == null || !number.matches("\\+[1-9]\\d{7,14}")) {
            throw ApiException.invalid("identifier.number", "Numéro au format international attendu");
        }
        synchronized (state) {
            var contact = new SimState.Contact(
                    business.id, SimState.id(), body.name(), body.paymentMethod(), Map.of("number", number));
            state.contacts.put(contact.id(), contact);
            return contact.view();
        }
    }

    @PostMapping("/transfers")
    Map<String, Object> createTransfer(HttpServletRequest request, @RequestBody NewTransfer body) {
        var business = auth.merchant(request);
        ownStore(business, body.storeId());
        Check.present(body.contactId(), "contactId");
        long amount = Check.present(body.amountCents(), "amountCents");
        if (amount < 500 || amount > MAX_CENTS) {
            throw ApiException.invalid("amountCents", "De 500 à " + MAX_CENTS);
        }
        Check.oneOf(body.currency(), "currency", "XOF");
        if (body.description() != null) {
            Check.length(body.description(), 0, 255, "description");
        }
        if (body.reference() != null) {
            Check.length(body.reference(), 5, 100, "reference");
        }
        return operations.transfer(business, body);
    }

    @GetMapping("/transfers/{id}")
    Map<String, Object> transfer(HttpServletRequest request, @PathVariable String id) {
        var business = auth.merchant(request);
        synchronized (state) {
            var transfer = state.transfers.get(id);
            if (transfer == null || !transfer.businessId.equals(business.id)) {
                throw new ApiException(404, "transfer_not_found", "Transfer not found");
            }
            return transfer.view();
        }
    }

    /**
     * Pas de filtre par référence : Jèko n'en documente pas. L'appelant parcourt les pages et compare le champ
     * {@code reference}.
     */
    @GetMapping("/transactions")
    Map<String, Object> transactions(
            HttpServletRequest request,
            @RequestParam(required = false) String storeId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int limit,
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate) {
        var business = auth.merchant(request);
        if (page < 1 || limit < 1 || limit > 100) {
            throw ApiException.invalid("limit", "page ≥ 1 et limit de 1 à 100");
        }
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        LocalDate start = date(startDate, today.minusDays(7), "startDate");
        LocalDate end = date(endDate, today, "endDate");
        if (end.isAfter(start.plusDays(90))) {
            throw ApiException.invalid("endDate", "90 jours au plus après startDate");
        }
        synchronized (state) {
            var found = state.transactions.stream()
                    .filter(t -> t.businessId.equals(business.id))
                    .filter(t -> storeId == null || storeId.equals(t.storeId))
                    .filter(t -> {
                        LocalDate day = LocalDate.parse(t.createdAt.substring(0, 10));
                        return !day.isBefore(start) && !day.isAfter(end);
                    })
                    .toList()
                    .reversed();
            var data = found.stream()
                    .skip((page - 1L) * limit)
                    .limit(limit)
                    .map(t -> map(
                            "id", t.id,
                            "type", t.type,
                            "status", t.status,
                            "amount", Money.xof(t.amountCents),
                            "fees", Money.xof(t.feeCents),
                            "currency", "XOF",
                            "paymentMethod", t.paymentMethod,
                            "counterpartLabel", t.counterpartLabel,
                            "counterpartIdentifier", t.counterpartIdentifier,
                            "description", t.description,
                            "reference", t.reference,
                            // Date ISO, comme dans la documentation de Jèko.
                            "createdAt", t.createdAt.replace(' ', 'T') + "Z"))
                    .toList();
            return map("total", found.size(), "perPage", limit, "currentPage", page, "data", data);
        }
    }

    private static LocalDate date(String value, LocalDate fallback, String field) {
        try {
            return value == null ? fallback : LocalDate.parse(value);
        } catch (DateTimeParseException e) {
            throw ApiException.invalid(field, "Date AAAA-MM-JJ attendue");
        }
    }

    /** Le magasin peut être omis ; un autre que le sien est refusé. */
    private static void ownStore(SimState.Business business, String storeId) {
        if (storeId != null && !storeId.equals(business.storeId)) {
            throw ApiException.forbidden();
        }
    }

    private static Map<String, Object> view(SimState.PaymentRequest payment) {
        Map<String, Object> view = map(
                "id", payment.id,
                "storeId", payment.storeId,
                "reference", payment.reference,
                "type", "redirect",
                "paymentMethod", payment.paymentMethod,
                "status", payment.status,
                "errorReason", payment.errorReason);
        var transaction = payment.transaction;
        if (transaction != null) {
            view.put(
                    "transaction",
                    map(
                            "id", transaction.id,
                            "amount", Money.xof(transaction.amountCents),
                            "fees", Money.xof(transaction.feeCents),
                            "status", transaction.status,
                            "counterpartLabel", transaction.counterpartLabel,
                            "counterpartIdentifier", transaction.counterpartIdentifier,
                            "description", transaction.description,
                            "executedAt", transaction.executedAt));
        }
        return view;
    }
}
