package ci.butiki.notifications.messaging;

import ci.butiki.notifications.Countries;
import ci.butiki.notifications.NotificationsMetrics;
import ci.butiki.notifications.contact.MerchantContacts;
import ci.butiki.notifications.contact.OrderContacts;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.transaction.support.TransactionOperations;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Consomme {@code commerce.order.created} : enregistre les contacts du client et du commerçant, puis met en file l'accusé de réception
 * du client et l'alerte du commerçant (par e-mail en mode économe, s'il en a un ; sinon par SMS).
 */
class OrderCreatedConsumer extends OrderEventConsumer {

    static final String TYPE = RabbitTopology.ORDER_CREATED_KEY;
    private static final String QUEUE = RabbitTopology.ORDER_CREATED_QUEUE;

    private final OrderContacts contacts;
    private final MerchantContacts merchants;
    private final OrderMessages messages;
    private final String merchantOrdersUrl;
    private final boolean reducedSms;

    OrderCreatedConsumer(
            JsonMapper json,
            TransactionOperations transactions,
            ProcessedEvents processedEvents,
            OrderContacts contacts,
            MerchantContacts merchants,
            OrderMessages messages,
            String merchantOrdersUrl,
            boolean reducedSms,
            NotificationsMetrics metrics) {
        super(QUEUE, json, transactions, processedEvents, metrics);
        this.contacts = contacts;
        this.merchants = merchants;
        this.messages = messages;
        this.merchantOrdersUrl = merchantOrdersUrl;
        this.reducedSms = reducedSms;
    }

    @RabbitListener(queues = QUEUE)
    void onMessage(Message message) {
        consume(message);
    }

    @Override
    boolean handles(String type) {
        return TYPE.equals(type);
    }

    @Override
    Runnable prepare(EventEnvelope event) {
        OrderCreated order = OrderCreated.of(event.data());
        String locale = Countries.languageOf(order.shopCountry(), order.phone());
        String total = OrderMessages.total(order.totalAmount(), order.currency(), locale);
        return () -> {
            boolean known = contacts.save(
                    event.shopId(),
                    order.orderId(),
                    new OrderContacts.Contact(
                            order.phone(),
                            locale,
                            order.orderNumber(),
                            order.shopName(),
                            order.shopSlug(),
                            order.deliveryMethod(),
                            order.pickupName()));
            merchants.save(
                    event.shopId(),
                    new MerchantContacts.Contact(order.merchantPhone(), order.merchantEmail(), order.shopCountry()));
            if (known) {
                acknowledge(event, order, locale, total);
            }
            alertMerchant(event, order, total);
        };
    }

    /** Accusé de réception : obligatoire, il part même si le lien de suivi ne peut pas être construit. */
    private void acknowledge(EventEnvelope event, OrderCreated order, String locale, String total) {
        Map<String, String> vars = new HashMap<>();
        vars.put("shopName", Objects.requireNonNullElse(order.shopName(), "Butiki"));
        vars.put("orderNumber", order.orderNumber());
        vars.put("total", total);
        String template = "order-received-no-link";
        if (order.shopSlug() != null) {
            template = "order-received";
            vars.put("shopId", event.shopId().toString());
            vars.put("orderId", order.orderId().toString());
            vars.put("shopSlug", order.shopSlug());
        }
        messages.sms(event, template, OrderMessages.CUSTOMER, locale, order.phone(), vars);
    }

    private void alertMerchant(EventEnvelope event, OrderCreated order, String total) {
        boolean byEmail = reducedSms && order.merchantEmail() != null;
        if (!byEmail && order.merchantPhone() == null) {
            return;
        }
        String locale = Countries.languageOf(order.shopCountry(), order.merchantPhone());
        String template = "CASH_ON_DELIVERY".equals(order.paymentMethod())
                ? "merchant-new-order-cod"
                : "merchant-new-order-online";
        Map<String, String> vars =
                Map.of("orderNumber", order.orderNumber(), "total", total, "ordersUrl", merchantOrdersUrl);
        if (byEmail) {
            messages.email(event, template, OrderMessages.MERCHANT, locale, order.merchantEmail(), vars);
        } else {
            messages.sms(event, template, OrderMessages.MERCHANT, locale, order.merchantPhone(), vars);
        }
    }

    private record OrderCreated(
            UUID orderId,
            String orderNumber,
            long totalAmount,
            String currency,
            String paymentMethod,
            String phone,
            String shopName,
            String shopSlug,
            String shopCountry,
            String deliveryMethod,
            String pickupName,
            String merchantPhone,
            String merchantEmail) {

        static OrderCreated of(JsonNode data) {
            return new OrderCreated(
                    OrderEventConsumer.orderId(data),
                    required(data, "orderNumber"),
                    amount(data, "totalAmount"),
                    required(data, "currency"),
                    required(data, "paymentMethod"),
                    required(data.path("customer"), "phone"),
                    optional(data, "shopName"),
                    optional(data, "shopSlug"),
                    optional(data, "shopCountry"),
                    optional(data.path("delivery"), "method"),
                    optional(data.path("delivery"), "pickupName"),
                    optional(data.path("merchant"), "phone"),
                    optional(data.path("merchant"), "email"));
        }
    }
}
