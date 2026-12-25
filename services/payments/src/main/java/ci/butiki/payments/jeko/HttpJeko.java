package ci.butiki.payments.jeko;

import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.Currency;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

/**
 * L'API Partner de Jèko en HTTP (developer.jeko.africa). Le faux Jèko parle le même HTTP : seule l'adresse change.
 *
 * <p>Jèko compte en centièmes quelle que soit la devise ; Butiki en unités mineures de la devise (ADR 0018).
 */
class HttpJeko implements JekoPartner, JekoMerchant {

    private static final String SERVICE_PROVIDERS = "/partner_api/service_providers";
    private static final int PAGE_SIZE = 100;
    private static final int MAX_PAGES = 10;
    private static final int MAX_STATEMENT_PAGES = 50;

    private final RestClient client;
    private final JekoCalls calls;
    private final JekoAddresses addresses;
    private final ApiCredentials partner;
    private final String platformKeyName;

    HttpJeko(RestClient client, JekoCalls calls, JekoAddresses addresses, JekoProperties properties) {
        this.client = client;
        this.calls = calls;
        this.addresses = addresses;
        this.partner = new ApiCredentials(properties.apiKeyId(), properties.apiKey());
        this.platformKeyName = properties.platformKeyName();
    }

    @Override
    public Business onboard(BusinessOnboarding request) {
        try {
            OnboardResponse response = calls.write(
                    "onboarding",
                    () -> post(partner(), SERVICE_PROVIDERS + "/business_onboarding", request, OnboardResponse.class));
            BusinessBody business = required(required(response).business());
            return new Business(required(business.id()), business.reference());
        } catch (JekoException e) {
            if (e.status() == 409 && "phone_already_in_use".equals(e.errorId())) {
                throw new PhoneAlreadyInUseException();
            }
            throw e;
        }
    }

    @Override
    public ApiKey createPlatformKey(String businessId) {
        var request = Map.of("merchantBusinessId", businessId, "name", platformKeyName);
        KeyResponse response = required(calls.write(
                "platform-key",
                () -> post(partner(), SERVICE_PROVIDERS + "/business_api_keys", request, KeyResponse.class)));
        return new ApiKey(businessId, new ApiCredentials(required(response.id()), required(response.key())));
    }

    @Override
    public void assignFeeCatalog(String businessId, String feeCatalogId) {
        ApiCredentials credentials = partner();
        // Remplace l'assignation précédente : répéter donne le même résultat.
        calls.read(
                "fee-catalog",
                () -> client.put()
                        .uri(SERVICE_PROVIDERS + "/business_links/{business}/fee_catalog", businessId)
                        .headers(headers -> authenticate(headers, credentials))
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(Map.of("feeCatalogId", feeCatalogId))
                        .retrieve()
                        .toBodilessEntity());
    }

    @Override
    public WebhookSubscription subscribeWebhooks(String businessId, URI url) {
        var request = Map.of("merchantBusinessId", businessId, "url", url.toString(), "name", platformKeyName);
        SubscriptionResponse response = required(calls.write(
                "webhook-subscribe",
                () -> post(
                        partner(),
                        SERVICE_PROVIDERS + "/business_webhook_subscriptions",
                        request,
                        SubscriptionResponse.class)));
        return new WebhookSubscription(required(response.id()), required(response.secret()));
    }

    @Override
    public List<String> webhookSubscriptionIds(String businessId) {
        ApiCredentials credentials = partner();
        SubscriptionResponse[] found = required(calls.read(
                "webhook-list",
                () -> get(
                        credentials,
                        SubscriptionResponse[].class,
                        SERVICE_PROVIDERS + "/business_webhook_subscriptions?merchantBusinessId={business}",
                        businessId)));
        return Arrays.stream(found).map(s -> required(s.id())).toList();
    }

    @Override
    public void deleteWebhookSubscription(String businessId, String subscriptionId) {
        ApiCredentials credentials = partner();
        try {
            calls.read(
                    "webhook-delete",
                    () -> client.delete()
                            .uri(
                                    SERVICE_PROVIDERS
                                            + "/business_webhook_subscriptions/{id}?merchantBusinessId={business}",
                                    subscriptionId,
                                    businessId)
                            .headers(headers -> authenticate(headers, credentials))
                            .retrieve()
                            .toBodilessEntity());
        } catch (JekoException e) {
            if (e.status() != 404) {
                throw e;
            }
        }
    }

    @Override
    public List<City> cities() {
        ApiCredentials credentials = partner();
        City[] cities = required(
                calls.read("locations", () -> get(credentials, City[].class, SERVICE_PROVIDERS + "/locations")));
        return Arrays.asList(cities);
    }

    @Override
    public List<ActivityCategory> activityCategories() {
        ApiCredentials credentials = partner();
        ActivityCategory[] categories = required(calls.read(
                "activities", () -> get(credentials, ActivityCategory[].class, SERVICE_PROVIDERS + "/activities")));
        return Arrays.asList(categories);
    }

    @Override
    public Compliance startCompliance(String businessId, ComplianceType type, URI callback) {
        var request = Map.of(
                "type",
                type.name().toLowerCase(Locale.ROOT),
                "merchantBusinessId",
                businessId,
                "callbackUrl",
                callback.toString());
        return compliance(calls.write(
                "compliance-start",
                () -> post(
                        partner(),
                        SERVICE_PROVIDERS + "/compliance_verifications",
                        request,
                        ComplianceResponse.class)));
    }

    @Override
    public Compliance compliance(String id) {
        ApiCredentials credentials = partner();
        return compliance(calls.read(
                "compliance-read",
                () -> get(
                        credentials,
                        ComplianceResponse.class,
                        SERVICE_PROVIDERS + "/compliance_verifications/{id}",
                        id)));
    }

    @Override
    public List<Store> stores(ApiCredentials credentials) {
        Store[] stores = required(calls.read("stores", () -> get(credentials, Store[].class, "/partner_api/stores")));
        return Arrays.asList(stores);
    }

    @Override
    public PaymentRequest createPaymentRequest(MerchantKey key, NewPaymentRequest request) {
        var body = new PaymentRequestBody(
                key.storeId(),
                toCents(request.amount()),
                request.amount().currency(),
                request.reference(),
                new PaymentDetails(
                        "redirect",
                        new RedirectData(
                                request.method().code(),
                                request.successUrl().toString(),
                                request.errorUrl().toString())));
        PaymentRequest created;
        try {
            created = paymentRequest(calls.write(
                    "payment-create",
                    () -> post(
                            key.credentials(), "/partner_api/payment_requests", body, PaymentRequestResponse.class)));
        } catch (JekoException e) {
            if (e.status() == 409) {
                throw new PaymentRequestAlreadyExistsException(e.errorId());
            }
            throw e;
        }
        if (created.redirectUrl() == null) {
            throw JekoException.unreadable("missing-redirect-url");
        }
        return created;
    }

    @Override
    public PaymentRequest paymentRequest(MerchantKey key, String id) {
        return paymentRequest(calls.read(
                "payment-read",
                () -> get(key.credentials(), PaymentRequestResponse.class, "/partner_api/payment_requests/{id}", id)));
    }

    @Override
    public Contact createContact(MerchantKey key, NewContact contact) {
        var body = Map.of(
                "name",
                contact.name(),
                "paymentMethod",
                contact.method().code(),
                "identifier",
                Map.of("number", contact.number()));
        Contact created = required(calls.write(
                "contact-create", () -> post(key.credentials(), "/partner_api/contacts", body, Contact.class)));
        return new Contact(required(created.id()));
    }

    @Override
    public Transfer createTransfer(MerchantKey key, NewTransfer transfer) {
        var body = new TransferBody(
                key.storeId(),
                transfer.contactId(),
                toCents(transfer.amount()),
                transfer.amount().currency(),
                transfer.description(),
                transfer.reference());
        try {
            TransferResponse response = required(calls.write(
                    "transfer-create",
                    () -> post(key.credentials(), "/partner_api/transfers", body, TransferResponse.class)));
            return transfer(response);
        } catch (JekoException e) {
            if (e.status() == 409) {
                throw new TransferAlreadyExistsException(e.errorId());
            }
            throw e;
        }
    }

    @Override
    public Transfer transfer(MerchantKey key, String id) {
        return transfer(required(calls.read(
                "transfer-read",
                () -> get(key.credentials(), TransferResponse.class, "/partner_api/transfers/{id}", id))));
    }

    @Override
    public Optional<Transaction> findTransfer(MerchantKey key, String reference, LocalDate since) {
        // Un jour de marge pour les fuseaux ; sans date, Jèko ne remonterait que sept jours.
        LocalDate start = since.minusDays(1);
        long seen = 0;
        for (int page = 1; page <= MAX_PAGES; page++) {
            TransactionPage result = transactions(key, page, start);
            List<TransactionBody> data = required(result.data());
            Optional<TransactionBody> found = data.stream()
                    .filter(t -> "transfer".equals(t.type()) && reference.equals(t.reference()))
                    .findFirst();
            if (found.isPresent()) {
                return found.map(this::transaction);
            }
            seen += data.size();
            // Ne jamais répondre « introuvable » sans avoir tout lu : un second reversement pourrait partir.
            if (seen >= required(result.total())) {
                return Optional.empty();
            }
            if (data.isEmpty()) {
                throw JekoException.unreadable("incomplete-transactions");
            }
        }
        throw JekoException.unreadable("too-many-transactions");
    }

    @Override
    public List<StatementLine> statement(MerchantKey key, LocalDate from) {
        // Un mouvement arrivé pendant la lecture décale les pages : une ligne peut revenir, aucune ne manque.
        Map<String, TransactionBody> lines = new LinkedHashMap<>();
        long seen = 0;
        for (int page = 1; page <= MAX_STATEMENT_PAGES; page++) {
            TransactionPage result = transactions(key, page, from);
            List<TransactionBody> data = required(result.data());
            data.forEach(t -> lines.put(required(t.id()), t));
            seen += data.size();
            if (seen >= required(result.total())) {
                return lines.values().stream()
                        .filter(t -> "payment".equals(t.type()) || "transfer".equals(t.type()))
                        .map(HttpJeko::line)
                        .toList();
            }
            if (data.isEmpty()) {
                throw JekoException.unreadable("incomplete-transactions");
            }
        }
        throw JekoException.unreadable("too-many-transactions");
    }

    private TransactionPage transactions(MerchantKey key, int page, LocalDate start) {
        return required(calls.read(
                "transactions",
                () -> get(
                        key.credentials(),
                        TransactionPage.class,
                        "/partner_api/transactions?storeId={store}&page={page}&limit={limit}&startDate={start}",
                        key.storeId(),
                        page,
                        PAGE_SIZE,
                        start)));
    }

    private static StatementLine line(TransactionBody body) {
        Instant createdAt;
        try {
            createdAt = Instant.parse(required(body.createdAt()));
        } catch (DateTimeParseException e) {
            throw JekoException.unreadable("unreadable-date");
        }
        return new StatementLine(
                body.id(),
                enumValue(StatementLine.Movement.class, body.type()),
                status(body.status()),
                money(body.amount(), false),
                body.reference(),
                createdAt);
    }

    private ApiCredentials partner() {
        if (partner.keyId().isBlank() || partner.key().isBlank()) {
            throw JekoException.notSent("partner-key-missing");
        }
        return partner;
    }

    private static void authenticate(HttpHeaders headers, ApiCredentials credentials) {
        headers.set("X-API-KEY-ID", credentials.keyId());
        headers.set("X-API-KEY", credentials.key());
    }

    private <T> T get(ApiCredentials credentials, Class<T> type, String uri, Object... variables) {
        return client.get()
                .uri(uri, variables)
                .headers(headers -> authenticate(headers, credentials))
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .body(type);
    }

    private <T> T post(ApiCredentials credentials, String uri, Object body, Class<T> type) {
        return client.post()
                .uri(uri)
                .headers(headers -> authenticate(headers, credentials))
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(type);
    }

    private Compliance compliance(ComplianceResponse response) {
        ComplianceResponse body = required(response);
        return new Compliance(
                required(body.id()),
                enumValue(ComplianceType.class, body.type()),
                enumValue(ComplianceStatus.class, body.status()),
                body.merchantBusinessId(),
                addresses.browserUrl(required(body.url())));
    }

    private PaymentRequest paymentRequest(PaymentRequestResponse response) {
        PaymentRequestResponse body = required(response);
        return new PaymentRequest(
                required(body.id()),
                body.reference(),
                status(body.status()),
                body.redirectUrl() == null ? null : addresses.browserUrl(body.redirectUrl()),
                body.errorReason(),
                body.transaction() == null ? null : transaction(body.transaction()));
    }

    private Transfer transfer(TransferResponse response) {
        return new Transfer(
                required(response.id()),
                response.reference(),
                status(response.status()),
                money(response.amount(), false),
                fees(response.fees()));
    }

    private Transaction transaction(TransactionBody body) {
        return new Transaction(
                required(body.id()),
                status(body.status()),
                money(body.amount(), false),
                fees(body.fees()),
                body.counterpartIdentifier());
    }

    private static OperationStatus status(String value) {
        return enumValue(OperationStatus.class, value);
    }

    private static <E extends Enum<E>> E enumValue(Class<E> type, String value) {
        try {
            return Enum.valueOf(type, required(value).toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw JekoException.unreadable("unknown-" + type.getSimpleName());
        }
    }

    private static <T> T required(T value) {
        if (value == null) {
            throw JekoException.unreadable("incomplete-response");
        }
        return value;
    }

    static long toCents(Money money) {
        return Math.multiplyExact(money.amount(), centsPerMinorUnit(money.currency()));
    }

    /** Les frais sont arrondis à l'unité supérieure (cas le pire) ; un montant doit tomber juste. */
    /** Jèko ne les donne pas toujours : l'argent a bougé quand même, le résultat doit se lire. */
    private static Money fees(MoneyBody body) {
        return body == null ? null : money(body, true);
    }

    private static Money money(MoneyBody body, boolean roundUp) {
        MoneyBody money = required(body);
        long factor = centsPerMinorUnit(required(money.currency()));
        if (!roundUp && money.amount() % factor != 0) {
            throw JekoException.unreadable("inexact-amount");
        }
        return new Money(Math.ceilDiv(money.amount(), factor), money.currency());
    }

    private static long centsPerMinorUnit(String currency) {
        int digits = Currency.getInstance(currency).getDefaultFractionDigits();
        return switch (digits) {
            case 0 -> 100;
            case 1 -> 10;
            case 2 -> 1;
            default -> throw new IllegalArgumentException("Devise non gérée par Jèko : " + currency);
        };
    }

    // Formats d'échange : les noms sont ceux de Jèko.

    private record OnboardResponse(BusinessBody business) {}

    private record BusinessBody(String id, String reference) {}

    private record KeyResponse(String id, String key) {}

    private record SubscriptionResponse(String id, String secret) {}

    private record ComplianceResponse(String id, String type, String status, String merchantBusinessId, String url) {}

    private record PaymentRequestBody(
            String storeId, long amountCents, String currency, String reference, PaymentDetails paymentDetails) {}

    private record PaymentDetails(String type, RedirectData data) {}

    private record RedirectData(String paymentMethod, String successUrl, String errorUrl) {}

    private record PaymentRequestResponse(
            String id,
            String reference,
            String status,
            String redirectUrl,
            String errorReason,
            TransactionBody transaction) {}

    private record TransferBody(
            String storeId,
            String contactId,
            long amountCents,
            String currency,
            String description,
            String reference) {}

    private record TransferResponse(String id, String reference, String status, MoneyBody amount, MoneyBody fees) {}

    private record TransactionPage(Long total, List<TransactionBody> data) {}

    private record TransactionBody(
            String id,
            String type,
            String status,
            String reference,
            MoneyBody amount,
            MoneyBody fees,
            String counterpartIdentifier,
            String createdAt) {}

    private record MoneyBody(long amount, String currency) {}
}
