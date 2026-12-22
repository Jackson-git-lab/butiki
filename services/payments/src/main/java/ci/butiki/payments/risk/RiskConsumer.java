package ci.butiki.payments.risk;

import ci.butiki.messaging.ProcessedEvents;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.UUID;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Lit les événements de commande et de paiement pour le moteur de risque. Dans une seule transaction : marque de
 * dédoublonnage, observation, règles, dossier. Un événement d'abonnement est ignoré.
 */
class RiskConsumer {

    private static final Logger LOG = LoggerFactory.getLogger(RiskConsumer.class);
    private static final Pattern HEX_64 = Pattern.compile("^[0-9a-f]{64}$");

    private final JsonMapper json;
    private final ProcessedEvents processed;
    private final TransactionTemplate transactions;
    private final RiskEngine engine;
    private final RiskHashes hashes;

    RiskConsumer(
            JsonMapper json,
            ProcessedEvents processed,
            TransactionTemplate transactions,
            RiskEngine engine,
            RiskHashes hashes) {
        this.json = json;
        this.processed = processed;
        this.transactions = transactions;
        this.engine = engine;
        this.hashes = hashes;
    }

    @RabbitListener(queues = RiskMessaging.QUEUE, containerFactory = RiskMessaging.FACTORY)
    void onMessage(Message message) {
        RiskEvent event = parse(message.getBody());
        if (event == null) {
            return;
        }
        transactions.executeWithoutResult(tx -> {
            if (processed.markProcessed(RiskMessaging.QUEUE, event.id())) {
                engine.handle(event);
            }
        });
    }

    /** @return l'événement, ou {@code null} s'il n'intéresse pas le moteur (autre type, abonnement) */
    RiskEvent parse(byte[] body) {
        try {
            JsonNode root = json.readTree(body);
            RiskEvent.Kind kind = RiskMessaging.kindOf(root.path("type").asString(""));
            if (kind == null) {
                LOG.debug(
                        "Événement ignoré par le moteur de risque : {}",
                        root.path("type").asString(""));
                return null;
            }
            if (root.path("version").asInt(0) != 1) {
                throw new AmqpRejectAndDontRequeueException("Version d'événement inattendue");
            }
            JsonNode data = root.path("data");
            if ("SUBSCRIPTION".equals(data.path("purpose").asString("ORDER"))) {
                return null;
            }
            UUID id = UUID.fromString(root.path("id").asString(""));
            UUID shopId = UUID.fromString(root.path("shopId").asString(""));
            Instant at = Instant.parse(root.path("occurredAt").asString(""));
            UUID orderId = UUID.fromString(data.path("orderId").asString(""));
            return switch (kind) {
                case ORDER_CREATED -> created(id, shopId, at, orderId, data);
                case ORDER_CANCELLED ->
                    new RiskEvent(
                            id,
                            kind,
                            shopId,
                            at,
                            orderId,
                            null,
                            null,
                            null,
                            null,
                            null,
                            data.path("reason").asString(null),
                            null,
                            null);
                case ORDER_REFUNDED ->
                    new RiskEvent(
                            id,
                            kind,
                            shopId,
                            at,
                            orderId,
                            optionalUuid(data, "paymentId"),
                            null,
                            null,
                            null,
                            null,
                            null,
                            optionalLong(data, "totalAmount"),
                            data.path("currency").asString(null));
                case PAYMENT_FAILED ->
                    new RiskEvent(
                            id,
                            kind,
                            shopId,
                            at,
                            orderId,
                            UUID.fromString(data.path("paymentId").asString("")),
                            null,
                            null,
                            null,
                            null,
                            data.path("reason").asString(null),
                            null,
                            null);
                case PAYMENT_CONFIRMED ->
                    new RiskEvent(
                            id,
                            kind,
                            shopId,
                            at,
                            orderId,
                            UUID.fromString(data.path("paymentId").asString("")),
                            null,
                            null,
                            null,
                            null,
                            null,
                            optionalLong(data, "amount"),
                            data.path("currency").asString(null));
            };
        } catch (JacksonException | IllegalArgumentException | DateTimeParseException e) {
            // Sans le corps du message : il peut contenir un numéro ou un nom.
            throw new AmqpRejectAndDontRequeueException(
                    "Événement illisible : " + e.getClass().getSimpleName());
        }
    }

    private RiskEvent created(UUID id, UUID shopId, Instant at, UUID orderId, JsonNode data) {
        JsonNode customer = data.path("customer");
        String ip = data.path("clientIpHash").asString("");
        return new RiskEvent(
                id,
                RiskEvent.Kind.ORDER_CREATED,
                shopId,
                at,
                orderId,
                null,
                hashes.phone(customer.path("phone").asString(null)),
                hashes.name(customer.path("name").asString(null)),
                HEX_64.matcher(ip).matches() ? ip : null,
                data.path("paymentMethod").asString(null),
                null,
                optionalLong(data, "totalAmount"),
                data.path("currency").asString(null));
    }

    private static UUID optionalUuid(JsonNode data, String field) {
        JsonNode node = data.path(field);
        return node.isMissingNode() || node.isNull() ? null : UUID.fromString(node.asString(""));
    }

    private static Long optionalLong(JsonNode data, String field) {
        JsonNode node = data.path(field);
        return node.isNumber() ? node.asLong() : null;
    }
}
