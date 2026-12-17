package ci.butiki.jekosim;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Tout l'état du simulateur, en mémoire. Les lectures et écritures se font sous {@code synchronized (state)}.
 */
@Component
class SimState {

    private static final DateTimeFormatter EXECUTED_AT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    final Map<String, Business> businesses = new LinkedHashMap<>();
    /** Clés plateforme : identifiant de clé vers clé. */
    final Map<String, ApiKey> apiKeys = new LinkedHashMap<>();

    final Map<String, Contact> contacts = new LinkedHashMap<>();
    final Map<String, PaymentRequest> paymentRequests = new LinkedHashMap<>();
    final Map<String, Transfer> transfers = new LinkedHashMap<>();
    final Map<String, Compliance> compliances = new LinkedHashMap<>();
    /** Abonnements aux webhooks : identifiant du marchand vers abonnement. */
    final Map<String, Subscription> subscriptions = new LinkedHashMap<>();

    final List<Transaction> transactions = new ArrayList<>();

    /** Change à chaque remise à zéro : les tâches différées d'avant sont abandonnées. */
    private int generation;

    synchronized int generation() {
        return generation;
    }

    synchronized void reset() {
        generation++;
        businesses.clear();
        apiKeys.clear();
        contacts.clear();
        paymentRequests.clear();
        transfers.clear();
        compliances.clear();
        subscriptions.clear();
        transactions.clear();
    }

    Business business(String id) {
        return businesses.get(id);
    }

    static String id() {
        return UUID.randomUUID().toString();
    }

    static String shortId(String prefix) {
        return prefix + "_" + UUID.randomUUID().toString().replace("-", "");
    }

    static String now() {
        return LocalDateTime.now(ZoneOffset.UTC).format(EXECUTED_AT);
    }

    static final class Business {
        public final String id;
        public final String storeId;
        public final String name;
        public final String storeName;
        public final String ownerPhone;
        public long balance;
        public boolean kycSucceeded;
        public String feeCatalogId;

        Business(String name, String storeName, String ownerPhone) {
            this(id(), id(), name, storeName, ownerPhone);
        }

        Business(String id, String storeId, String name, String storeName, String ownerPhone) {
            this.id = id;
            this.storeId = storeId;
            this.name = name;
            this.storeName = storeName;
            this.ownerPhone = ownerPhone;
        }
    }

    record ApiKey(String id, String key, String businessId) {}

    record Subscription(
            String id,
            String businessId,
            String url,
            String name,
            List<String> events,
            String secret,
            String createdAt) {

        /** Sans le secret. */
        Map<String, Object> view() {
            return map(
                    "id", id,
                    "url", url,
                    "name", name,
                    "businessId", businessId,
                    "events", events,
                    "createdAt", createdAt,
                    "updatedAt", createdAt);
        }
    }

    record Contact(String businessId, String id, String name, String paymentMethod, Map<String, String> identifier) {

        Map<String, Object> view() {
            return map("id", id, "name", name, "paymentMethod", paymentMethod, "identifier", identifier);
        }
    }

    static final class PaymentRequest {
        public final String id = id();
        public String businessId;
        public String storeId;
        public String reference;
        public String paymentMethod;
        public long amountCents;
        public int feeBps;
        public String successUrl;
        public String errorUrl;
        public String status = "pending";
        public String errorReason;
        public Transaction transaction;
    }

    static final class Transfer {
        public final String id = shortId("wth");
        public String businessId;
        public String storeId;
        public String contactId;
        public String reference;
        public String description;
        public String createdAt;
        public Transaction transaction;

        Map<String, Object> view() {
            Map<String, Object> view = map(
                    "id", id,
                    "storeId", storeId,
                    "contactId", contactId,
                    "amount", Money.xof(transaction.amountCents),
                    "fees", Money.xof(transaction.feeCents),
                    "status", transaction.status,
                    "paymentMethod", transaction.paymentMethod,
                    "beneficiary", transaction.counterpartIdentifier,
                    "description", description,
                    "reference", reference,
                    "createdAt", createdAt);
            view.put("transaction", map("id", transaction.id, "status", transaction.status));
            return view;
        }
    }

    /** Mouvement d'un magasin : encaissement ({@code payment}) ou reversement ({@code transfer}). */
    static final class Transaction {
        public final String id = shortId("txn");
        public String businessId;
        public String storeId;
        public String type;
        public String status;
        public long amountCents;
        public long feeCents;
        public String paymentMethod;
        public String counterpartLabel;
        public String counterpartIdentifier;
        public String description;
        public String reference;
        public String createdAt;
        public String executedAt;
        /** Demande de paiement ou transfert à l'origine du mouvement. */
        public String sourceId;
    }

    static final class Compliance {
        public final String id = id();
        public String businessId;
        public String type;
        public String status = "pending";
        public String callbackUrl;

        Map<String, Object> view(String publicUrl) {
            Map<String, Object> view = map(
                    "id", id,
                    "type", type,
                    "status", status,
                    "merchantBusinessId", businessId,
                    "url", publicUrl + "/sim/compliance/" + id);
            if (callbackUrl != null) {
                view.put("callbackUrl", callbackUrl);
            }
            return view;
        }
    }

    /** Objet JSON ordonné, valeurs nulles comprises ({@code Map.of} les refuse). */
    static Map<String, Object> map(Object... pairs) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            map.put((String) pairs[i], pairs[i + 1]);
        }
        return map;
    }
}
