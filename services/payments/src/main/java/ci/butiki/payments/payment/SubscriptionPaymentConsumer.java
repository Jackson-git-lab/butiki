package ci.butiki.payments.payment;

import ci.butiki.messaging.ProcessedEvents;
import ci.butiki.payments.account.PlatformAccounts;
import java.time.Clock;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Consomme {@code commerce.subscription.awaiting-payment} : enregistre un essai de paiement de l'échéance sur le compte
 * Jèko de Butiki du pays, puis demande le paiement. Chaque clic du propriétaire republie l'événement : un essai encore
 * ouvert ou déjà payé ne change rien, un essai échoué ou expiré est suivi d'un nouveau. Un message inutilisable, un pays
 * sans compte ou des montants hors limites partent tout de suite en file morte.
 */
class SubscriptionPaymentConsumer {

    private static final Pattern COUNTRY = Pattern.compile("[A-Z]{2}");
    private static final int MAX_LABEL = 200;

    private final JsonMapper json;
    private final ProcessedEvents processed;
    private final TransactionTemplate transactions;
    private final PaymentStore store;
    private final Payments payments;
    private final PlatformAccounts platform;
    private final PaymentProperties properties;
    private final SubscriptionProperties subscription;
    private final Clock clock;

    SubscriptionPaymentConsumer(
            JsonMapper json,
            ProcessedEvents processed,
            TransactionTemplate transactions,
            PaymentStore store,
            Payments payments,
            PlatformAccounts platform,
            PaymentProperties properties,
            SubscriptionProperties subscription,
            Clock clock) {
        this.json = json;
        this.processed = processed;
        this.transactions = transactions;
        this.store = store;
        this.payments = payments;
        this.platform = platform;
        this.properties = properties;
        this.subscription = subscription;
        this.clock = clock;
    }

    @RabbitListener(queues = SubscriptionPaymentMessaging.QUEUE)
    void onMessage(Message message) {
        UUID eventId;
        Payment payment;
        try {
            JsonNode event = json.readTree(message.getBody());
            if (!SubscriptionPaymentMessaging.KEY.equals(event.path("type").asString(""))
                    || event.path("version").asInt(0) != 1) {
                throw new AmqpRejectAndDontRequeueException("Type ou version d'événement inattendu");
            }
            eventId = UUID.fromString(event.path("id").asString(""));
            payment = read(UUID.fromString(event.path("shopId").asString("")), event.path("data"));
        } catch (JacksonException | IllegalArgumentException | DateTimeParseException e) {
            throw new AmqpRejectAndDontRequeueException("Événement illisible", e);
        }
        check(payment);
        Boolean added = transactions.execute(tx -> {
            if (!processed.markProcessed(SubscriptionPaymentMessaging.QUEUE, eventId)) {
                return false;
            }
            Optional<Payment> latest = store.latestOfOrder(payment.orderId);
            if (latest.isEmpty()) {
                return store.insert(payment);
            }
            // Un autre clic : l'essai ouvert ou payé est gardé, un essai échoué ou expiré est suivi d'un nouveau. Un
            // paiement tardif de l'ancien essai donnerait un double paiement, que Commerce traite.
            Payment last = latest.get();
            if (!isFinishedUnpaid(last.status)
                    || last.attempt >= properties.request().maxAttempts()) {
                return false;
            }
            return store.insert(retake(last, payment));
        });
        if (Boolean.TRUE.equals(added)) {
            Payment latest = store.latestOfOrder(payment.orderId).orElseThrow();
            payments.process(latest.shopId, latest.id);
        }
    }

    private Payment read(UUID shopId, JsonNode data) {
        Payment payment =
                Payment.attempt(shopId, UUID.fromString(data.path("chargeId").asString("")), 1);
        payment.purpose = Purpose.SUBSCRIPTION;
        payment.platformCountry = data.path("country").asString("");
        payment.orderNumber = data.path("label").asString("");
        payment.currency = data.path("currency").asString("");
        payment.merchantAmount = number(data, "merchantAmount");
        payment.feeAmount = number(data, "feeAmount");
        payment.grossAmount = number(data, "grossAmount");
        payment.collectionRateBps = Math.toIntExact(number(data, "collectionRateBps"));
        payment.payoutRateBps = Math.toIntExact(number(data, "payoutRateBps"));
        payment.shopHost = subscription.host();
        Instant now = clock.instant();
        payment.deadlineAt = now.plus(subscription.window());
        payment.expiresAt = payment.deadlineAt;
        if (!COUNTRY.matcher(payment.platformCountry).matches()
                || payment.orderNumber.isBlank()
                || payment.orderNumber.length() > MAX_LABEL) {
            throw new IllegalArgumentException("Pays ou libellé de période invalide");
        }
        return payment;
    }

    private static boolean isFinishedUnpaid(PaymentStatus status) {
        return switch (status) {
            case FAILED, REQUEST_FAILED, EXPIRED, ABANDONED -> true;
            case CREATED, REQUESTED, SUCCEEDED, AMOUNT_MISMATCH -> false;
        };
    }

    /** Nouvel essai de la même échéance, avec un délai de paiement neuf. */
    private static Payment retake(Payment last, Payment event) {
        Payment next = last.next();
        next.deadlineAt = event.deadlineAt;
        next.expiresAt = event.expiresAt;
        return next;
    }

    private static long number(JsonNode data, String field) {
        JsonNode value = data.path(field);
        if (!value.isIntegralNumber() || value.asLong() < 0) {
            throw new IllegalArgumentException("Entier positif attendu : " + field);
        }
        return value.asLong();
    }

    /** Commerce calcule les frais ; Paiements vérifie seulement qu'ils restent dans les limites du compte de Butiki. */
    private void check(Payment payment) {
        var account = platform.find(payment.platformCountry)
                .orElseThrow(() -> new AmqpRejectAndDontRequeueException(
                        "Abonnement à payer dans un pays sans compte Jèko de Butiki : " + payment.platformCountry));
        if (!account.currency().equals(payment.currency)
                || payment.grossAmount <= 0
                || payment.grossAmount < payment.merchantAmount
                || payment.grossAmount - payment.merchantAmount != payment.feeAmount
                || payment.collectionRateBps > account.maxCollectionRateBps()
                || payment.payoutRateBps > account.maxPayoutRateBps()) {
            throw new AmqpRejectAndDontRequeueException("Montants ou taux refusés pour l'échéance " + payment.orderId);
        }
    }
}
