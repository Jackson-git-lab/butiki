package ci.butiki.notifications.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import ci.butiki.notifications.template.TemplateCatalog;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/** Messages sur les remboursements par transfert : au payeur quand il est fait, au commerçant quand il est bloqué. */
class RefundNotificationsTest extends RabbitTestSupport {

    private final UUID shopId = UUID.randomUUID();
    private final UUID orderId = UUID.randomUUID();

    @Autowired
    TemplateCatalog templates;

    @Autowired
    JsonMapper json;

    /** Messages mis en file : « rôle canal destinataire texte ». */
    private List<String> queued() {
        return jdbc.query(
                """
                        select recipient_role, recipient, channel, template, locale, variables::text as variables
                        from notifications.outgoing_messages
                        where template not like 'merchant-new-order%'
                        order by created_at
                        """,
                (rs, row) -> {
                    var variables =
                            json.readValue(rs.getString("variables"), new TypeReference<Map<String, String>>() {});
                    String template = rs.getString("template");
                    String locale = rs.getString("locale");
                    String text;
                    if ("EMAIL".equals(rs.getString("channel"))) {
                        var mail = templates.mail(template, locale, variables);
                        text = "[" + mail.subject() + "] " + mail.body();
                    } else {
                        text = templates.sms(template, locale, variables);
                    }
                    return rs.getString("recipient_role") + " " + rs.getString("channel") + " "
                            + rs.getString("recipient") + " " + text;
                });
    }

    private void createOrder(String country, String email) {
        String body = shopOrderCreated(UUID.randomUUID(), shopId, orderId, country, "XOF", "HOME");
        if (email != null) {
            body = body.replace(
                    "\"phone\":\"+2250700000001\"", "\"phone\":\"+2250700000001\",\"email\":\"" + email + "\"");
        }
        publish(body);
        await().atMost(Duration.ofSeconds(20))
                .untilAsserted(() -> assertThat(jdbc.queryForObject(
                                "select count(*) from notifications.merchant_contacts", Integer.class))
                        .isEqualTo(1));
    }

    private String refund(UUID eventId, String type, String reason) {
        String cause = reason == null ? "" : ",\"reason\":\"" + reason + "\"";
        return envelope(eventId, type, 1, shopId)
                .formatted("""
                        {"refundId":"%s","paymentId":"%s","orderId":"%s","orderNumber":"1049",\
                        "amount":17000,"currency":"XOF"%s}""".formatted(UUID.randomUUID(), UUID.randomUUID(), orderId, cause));
    }

    private void send(String type, String body) {
        rabbit.send("butiki.payments", type, new Message(body.getBytes(StandardCharsets.UTF_8)));
    }

    private void handle(String type, String reason) {
        var processed = meters.counter("butiki.notifications.events", "queue", REFUND_QUEUE, "outcome", "processed");
        double before = processed.count();
        send(type, refund(UUID.randomUUID(), type, reason));
        await().atMost(Duration.ofSeconds(20))
                .untilAsserted(() -> assertThat(processed.count()).isEqualTo(before + 1));
    }

    @Test
    void aCompletedRefundTellsThePayerThePriceReturned() {
        createOrder("CI", null);

        handle("payments.refund.completed", null);

        assertThat(queued())
                .containsExactly("CUSTOMER SMS +2250712345678 Chez Awa : 17 000 FCFA vous ont ete rembourses "
                        + "sur votre Wave pour la commande 1049.");
    }

    @Test
    void theRefundMessageFollowsTheLanguageOfTheOrder() {
        createOrder("GM", null);

        handle("payments.refund.completed", null);

        assertThat(queued())
                .singleElement()
                .satisfies(message -> assertThat(message)
                        .startsWith("CUSTOMER SMS ")
                        .contains("has been refunded to your Wave for order 1049."));
    }

    @Test
    void aRefundBlockedBecauseThePayoutLeftAsksTheMerchantToRefundAndDeclare() {
        createOrder("CI", null);

        handle("payments.refund.blocked", "PAYOUT_ALREADY_SENT");

        assertThat(queued())
                .singleElement()
                .satisfies(message -> assertThat(message)
                        .startsWith("MERCHANT SMS +2250700000001 BUTIKI : commande 1049, remboursement de 17 000 FCFA")
                        .contains("pro.butiki.ci/commandes"));
    }

    @Test
    void theMerchantIsMailedFirstWhenThereIsAnEmail() {
        createOrder("CI", "awa@example.com");

        handle("payments.refund.blocked", "PAYOUT_ALREADY_SENT");

        assertThat(queued())
                .singleElement()
                .satisfies(
                        message -> assertThat(message)
                                .startsWith(
                                        "MERCHANT EMAIL awa@example.com [Butiki : remboursement à faire vous-même, commande 1049]"));
    }

    @Test
    void otherBlockingReasonsGiveNoMessage() {
        createOrder("CI", null);

        handle("payments.refund.blocked", "INSUFFICIENT_BALANCE");

        assertThat(queued()).isEmpty();
    }

    @Test
    void theSameRefundEventGivesOneMessage() {
        createOrder("CI", null);
        String body = refund(UUID.randomUUID(), "payments.refund.completed", null);
        var duplicates = meters.counter("butiki.notifications.events", "queue", REFUND_QUEUE, "outcome", "duplicate");
        double before = duplicates.count();

        send("payments.refund.completed", body);
        send("payments.refund.completed", body);

        await().atMost(Duration.ofSeconds(20))
                .untilAsserted(() -> assertThat(duplicates.count()).isEqualTo(before + 1));
        assertThat(queued()).hasSize(1);
    }

    @Test
    void aRefundBeforeItsOrderEndsInTheDeadLetterQueue() {
        send("payments.refund.completed", refund(UUID.randomUUID(), "payments.refund.completed", null));

        assertThat(rabbit.receive(REFUND_DEAD_QUEUE, 20_000)).isNotNull();
        assertThat(queued()).isEmpty();
    }
}
