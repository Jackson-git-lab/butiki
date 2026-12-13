package ci.butiki.notifications.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import ci.butiki.notifications.template.TemplateCatalog;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.json.JsonMapper;

/** De l'événement au texte du message mis en file, avec le mode économe par défaut. */
class OrderNotificationsTest extends RabbitTestSupport {

    private final UUID shopId = UUID.randomUUID();
    private final UUID orderId = UUID.randomUUID();

    @Autowired
    TemplateCatalog templates;

    @Autowired
    JsonMapper json;

    /** Ce qui attend d'être envoyé : « rôle destinataire texte », dans l'ordre de création. */
    private List<String> queued() {
        return jdbc.query("""
                        select recipient_role, recipient, channel, template, locale, variables::text as variables
                        from notifications.outgoing_messages order by created_at, recipient_role
                        """, (rs, row) -> {
            Map<?, ?> raw = json.readValue(rs.getString("variables"), Map.class);
            var variables = new java.util.HashMap<String, String>();
            raw.forEach((key, value) -> variables.put((String) key, (String) value));
            // Le lien n'est pas enregistré avec le message : il est ajouté à l'écriture.
            assertThat(variables).doesNotContainKey("trackingUrl");
            String template = rs.getString("template");
            String locale = rs.getString("locale");
            String text;
            if ("EMAIL".equals(rs.getString("channel"))) {
                var mail = templates.mail(template, locale, variables);
                text = "[" + mail.subject() + "] " + mail.body();
            } else {
                text = templates.sms(template, locale, variables);
            }
            return rs.getString("recipient_role") + " " + rs.getString("recipient") + " " + text;
        });
    }

    private void awaitQueued(int count) {
        await().atMost(Duration.ofSeconds(20))
                .untilAsserted(() -> assertThat(queued()).hasSize(count));
    }

    private void publishStatus(String type, String data) {
        String body = envelope(UUID.randomUUID(), type, 1, shopId).formatted(data);
        rabbit.send("butiki.commerce", type, new org.springframework.amqp.core.Message(body.getBytes()));
    }

    private String order() {
        return "{\"orderId\":\"%s\",\"orderNumber\":\"1049\"}".formatted(orderId);
    }

    @Test
    void aNewOrderIsAcknowledgedAndReportedToTheMerchant() {
        publish(shopOrderCreated(UUID.randomUUID(), shopId, orderId, "CI", "XOF", "HOME"));

        awaitQueued(2);
        assertThat(queued())
                .anySatisfy(message -> assertThat(message)
                        .startsWith("CUSTOMER +2250712345678 Chez Awa : commande 1049 enregistrée, total 17 000 FCFA.")
                        .containsPattern("chez-awa\\.butiki\\.ci/s/[A-Za-z0-9]{12}$"))
                .contains("MERCHANT +2250700000001 BUTIKI : nouvelle commande 1049, 17 000 FCFA, "
                        + "paiement à la livraison. Voir : pro.butiki.ci/commandes");
    }

    @Test
    void languageAndCurrencyComeFromTheShop() {
        publish(shopOrderCreated(UUID.randomUUID(), shopId, orderId, "GM", "GMD", "HOME"));

        awaitQueued(2);
        assertThat(queued())
                .anySatisfy(message -> assertThat(message).contains("Chez Awa: order 1049 received, total 170 GMD."))
                .anySatisfy(message -> assertThat(message).contains("BUTIKI: new order 1049, 170 GMD"));
    }

    /** Publie un changement de statut et attend qu'il soit traité, qu'il donne un message ou non. */
    private void handleStatus(String type, String data) {
        var processed = meters.counter("butiki.notifications.events", "queue", STATUS_QUEUE, "outcome", "processed");
        double before = processed.count();
        publishStatus(type, data);
        await().atMost(Duration.ofSeconds(20))
                .untilAsserted(() -> assertThat(processed.count()).isEqualTo(before + 1));
    }

    private void createOrder(String deliveryMethod) {
        publish(shopOrderCreated(UUID.randomUUID(), shopId, orderId, "CI", "XOF", deliveryMethod));
        awaitQueued(2);
    }

    private String cancellation(String reason) {
        return "{\"orderId\":\"%s\",\"reason\":\"%s\"}".formatted(orderId, reason);
    }

    private List<String> toCustomer() {
        return queued().stream()
                .filter(message -> message.startsWith("CUSTOMER "))
                .toList();
    }

    @Test
    void theCustomerGetsOnlyTheShippingAfterTheAcknowledgement() {
        createOrder("HOME");

        handleStatus(
                "commerce.order.paid",
                "{\"orderId\":\"%s\",\"orderNumber\":\"1049\",\"totalAmount\":17000,\"currency\":\"XOF\"}"
                        .formatted(orderId));
        handleStatus("commerce.order.preparing", order());
        handleStatus("commerce.order.shipped", order());
        handleStatus("commerce.order.delivered", order());
        handleStatus("commerce.order.cancelled", cancellation("MERCHANT"));

        assertThat(toCustomer())
                .hasSize(2)
                .anySatisfy(message -> assertThat(message).contains("commande 1049 en route"));
    }

    @Test
    void aCancellationBeforeShippingIsTheSecondAndLastMessage() {
        createOrder("HOME");

        handleStatus("commerce.order.cancelled", cancellation("PAYMENT_EXPIRED"));
        handleStatus("commerce.order.shipped", order());

        assertThat(toCustomer())
                .hasSize(2)
                .anySatisfy(message -> assertThat(message).contains("rien n'a été prélevé"));
    }

    @Test
    void aPickupOrderIsAnnouncedReady() {
        createOrder("PICKUP");

        handleStatus("commerce.order.shipped", order());

        assertThat(toCustomer())
                .hasSize(2)
                .anySatisfy(message -> assertThat(message).contains("vous attend en boutique"));
    }

    @Test
    void aMerchantWithAnEmailIsNotTexted() {
        publish(shopOrderCreated(UUID.randomUUID(), shopId, orderId, "CI", "XOF", "HOME")
                .replace("\"phone\":\"+2250700000001\"", "\"phone\":\"+2250700000001\",\"email\":\"awa@example.com\""));

        awaitQueued(2);
        assertThat(queued())
                .contains(
                        "MERCHANT awa@example.com [Butiki : nouvelle commande 1049] "
                                + "Nouvelle commande 1049, 17 000 FCFA, paiement à la livraison. Voir : pro.butiki.ci/commandes")
                .noneMatch(message -> message.contains("+2250700000001"));
    }

    @Test
    void theSameStatusEventSendsOneMessage() {
        publish(shopOrderCreated(UUID.randomUUID(), shopId, orderId, "CI", "XOF", "HOME"));
        awaitQueued(2);
        String body =
                envelope(UUID.randomUUID(), "commerce.order.shipped", 1, shopId).formatted(order());
        var duplicates = meters.counter("butiki.notifications.events", "queue", STATUS_QUEUE, "outcome", "duplicate");
        double before = duplicates.count();

        rabbit.send(STATUS_QUEUE, new org.springframework.amqp.core.Message(body.getBytes()));
        rabbit.send(STATUS_QUEUE, new org.springframework.amqp.core.Message(body.getBytes()));

        await().atMost(Duration.ofSeconds(20))
                .untilAsserted(() -> assertThat(duplicates.count()).isEqualTo(before + 1));
        assertThat(queued()).hasSize(3);
    }

    @Test
    void aStatusWithoutItsContactEndsInTheDeadLetterQueue() {
        publishStatus("commerce.order.shipped", order());

        assertThat(rabbit.receive(STATUS_DEAD_QUEUE, 20_000)).isNotNull();
        assertThat(queued()).isEmpty();
    }
}
