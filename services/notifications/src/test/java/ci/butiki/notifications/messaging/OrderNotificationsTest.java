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

/** De l'événement au texte du SMS mis en file. */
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
                        select recipient_role, recipient, template, locale, variables::text as variables
                        from notifications.outgoing_messages order by created_at, recipient_role
                        """, (rs, row) -> {
            Map<?, ?> raw = json.readValue(rs.getString("variables"), Map.class);
            var variables = new java.util.HashMap<String, String>();
            raw.forEach((key, value) -> variables.put((String) key, (String) value));
            // Le lien n'est pas enregistré avec le message : il est ajouté à l'écriture.
            assertThat(variables).doesNotContainKey("trackingUrl");
            return rs.getString("recipient_role")
                    + " " + rs.getString("recipient")
                    + " " + templates.sms(rs.getString("template"), rs.getString("locale"), variables);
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

    @Test
    void theCustomerHearsOfEveryStatusChange() {
        publish(shopOrderCreated(UUID.randomUUID(), shopId, orderId, "CI", "XOF", "HOME"));
        awaitQueued(2);

        publishStatus(
                "commerce.order.paid",
                "{\"orderId\":\"%s\",\"orderNumber\":\"1049\",\"totalAmount\":17000,\"currency\":\"XOF\"}"
                        .formatted(orderId));
        publishStatus("commerce.order.preparing", order());
        publishStatus("commerce.order.shipped", order());
        publishStatus("commerce.order.delivered", order());
        publishStatus("commerce.order.cancelled", "{\"orderId\":\"%s\",\"reason\":\"MERCHANT\"}".formatted(orderId));

        awaitQueued(7);
        assertThat(String.join("\n", queued()))
                .contains("paiement de 17 000 FCFA confirmé pour la commande 1049")
                .contains("votre commande 1049 est en préparation")
                .contains("commande 1049 en route")
                .contains("commande 1049 livrée")
                .contains("votre commande 1049 est annulée");
    }

    @Test
    void aPickupOrderIsNeitherOnItsWayNorDelivered() {
        publish(shopOrderCreated(UUID.randomUUID(), shopId, orderId, "CI", "XOF", "PICKUP"));
        awaitQueued(2);

        publishStatus("commerce.order.shipped", order());
        publishStatus("commerce.order.delivered", order());
        publishStatus(
                "commerce.order.cancelled", "{\"orderId\":\"%s\",\"reason\":\"PAYMENT_EXPIRED\"}".formatted(orderId));

        awaitQueued(5);
        assertThat(String.join("\n", queued()))
                .contains("vous attend en boutique")
                .contains("commande 1049 retirée")
                .contains("rien n'a été prélevé");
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
