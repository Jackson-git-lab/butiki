package ci.butiki.notifications.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import ci.butiki.notifications.template.TemplateCatalog;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/** Messages au commerçant sur ses paiements, avec le mode économe par défaut. */
class MerchantPaymentNotificationsTest extends RabbitTestSupport {

    private final UUID shopId = UUID.randomUUID();
    private final UUID orderId = UUID.randomUUID();

    @Autowired
    TemplateCatalog templates;

    @Autowired
    JsonMapper json;

    /** Messages au commerçant : « canal destinataire texte ». */
    private List<String> toMerchant() {
        return jdbc.query(
                """
                        select recipient, channel, template, locale, variables::text as variables
                        from notifications.outgoing_messages
                        where recipient_role = 'MERCHANT' and template not like 'merchant-new-order%'
                        order by created_at
                        """,
                (rs, row) -> {
                    var variables = json.readValue(
                            rs.getString("variables"), new TypeReference<java.util.Map<String, String>>() {});
                    String template = rs.getString("template");
                    String locale = rs.getString("locale");
                    String text;
                    if ("EMAIL".equals(rs.getString("channel"))) {
                        var mail = templates.mail(template, locale, variables);
                        text = "[" + mail.subject() + "] " + mail.body();
                    } else {
                        text = templates.sms(template, locale, variables);
                    }
                    return rs.getString("channel") + " " + rs.getString("recipient") + " " + text;
                });
    }

    private void createOrder(String country, String currency, String email) {
        String body = shopOrderCreated(UUID.randomUUID(), shopId, orderId, country, currency, "HOME");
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

    private void send(String exchange, String key, String body) {
        rabbit.send(exchange, key, new Message(body.getBytes(StandardCharsets.UTF_8)));
    }

    private String payout(UUID eventId, String type, String reason) {
        String cause = reason == null ? "" : ",\"reason\":\"" + reason + "\"";
        return envelope(eventId, type, 1, shopId)
                .formatted("""
                        {"payoutId":"%s","paymentId":"%s","orderId":"%s","orderNumber":"1049",\
                        "amount":17000,"currency":"XOF"%s}""".formatted(UUID.randomUUID(), UUID.randomUUID(), orderId, cause));
    }

    private void handle(String queue, String exchange, String key, String body) {
        var processed = meters.counter("butiki.notifications.events", "queue", queue, "outcome", "processed");
        double before = processed.count();
        send(exchange, key, body);
        await().atMost(Duration.ofSeconds(20))
                .untilAsserted(() -> assertThat(processed.count()).isEqualTo(before + 1));
    }

    private void handlePayout(String type, String reason) {
        handle(PAYOUT_QUEUE, "butiki.payments", type, payout(UUID.randomUUID(), type, reason));
    }

    private void handleReady(String data) {
        String type = "commerce.shop.payment-ready";
        handle(
                READY_QUEUE,
                "butiki.commerce",
                type,
                envelope(UUID.randomUUID(), type, 1, shopId).formatted(data));
    }

    @Test
    void aCompletedPayoutIsNeverTextedByDefault() {
        createOrder("CI", "XOF", null);

        handlePayout("payments.payout.completed", null);

        assertThat(toMerchant()).isEmpty();
    }

    @Test
    void aCompletedPayoutIsMailedWhenThereIsAnEmail() {
        createOrder("CI", "XOF", "awa@example.com");

        handlePayout("payments.payout.completed", null);

        assertThat(toMerchant())
                .singleElement()
                .satisfies(message -> assertThat(message)
                        .startsWith("EMAIL awa@example.com [Butiki : reversement fait, commande 1049] 17 000 FCFA"));
    }

    @Test
    void aBlockedPayoutIsTextedAndAsksForAction() {
        createOrder("CI", "XOF", null);

        handlePayout("payments.payout.blocked", "TRANSFER_REFUSED");

        assertThat(toMerchant())
                .containsExactly("SMS +2250700000001 BUTIKI : reversement de 17 000 FCFA bloqué, commande 1049. "
                        + "Une action de votre part est requise : pro.butiki.ci/paiements");
    }

    @Test
    void aPayoutUnderReviewAsksNothingOfTheMerchant() {
        createOrder("GM", "XOF", null);

        handlePayout("payments.payout.blocked", "REVIEW_REQUIRED");

        assertThat(toMerchant())
                .singleElement()
                .satisfies(message -> assertThat(message)
                        .contains("is being checked by our team. You have nothing to do.")
                        .doesNotContain("pro.butiki.ci"));
    }

    @Test
    void theSamePayoutEventGivesOneMessage() {
        createOrder("CI", "XOF", null);
        String body = payout(UUID.randomUUID(), "payments.payout.blocked", "TRANSFER_REFUSED");
        var duplicates = meters.counter("butiki.notifications.events", "queue", PAYOUT_QUEUE, "outcome", "duplicate");
        double before = duplicates.count();

        send("butiki.payments", "payments.payout.blocked", body);
        send("butiki.payments", "payments.payout.blocked", body);

        await().atMost(Duration.ofSeconds(20))
                .untilAsserted(() -> assertThat(duplicates.count()).isEqualTo(before + 1));
        assertThat(toMerchant()).hasSize(1);
    }

    @Test
    void aPayoutBeforeItsOrderEndsInTheDeadLetterQueue() {
        send(
                "butiki.payments",
                "payments.payout.blocked",
                payout(UUID.randomUUID(), "payments.payout.blocked", "TRANSFER_REFUSED"));

        assertThat(rabbit.receive(PAYOUT_DEAD_QUEUE, 20_000)).isNotNull();
        assertThat(toMerchant()).isEmpty();
    }

    @Test
    void aShopWithoutAnyOrderLearnsItsAccountIsReady() {
        handleReady("{\"shopCountry\":\"CI\",\"merchant\":{\"phone\":\"+2250700000002\"}}");

        assertThat(toMerchant())
                .containsExactly("SMS +2250700000002 BUTIKI : votre compte de paiement est pret. "
                        + "Vos clients peuvent maintenant payer en ligne.");
    }

    @Test
    void theEmailOfTheReadyEventIsUsedWithoutAnyOrder() {
        handleReady(
                "{\"shopCountry\":\"CI\",\"merchant\":{\"phone\":\"+2250700000002\",\"email\":\"awa@example.com\"}}");

        assertThat(toMerchant())
                .singleElement()
                .satisfies(message -> assertThat(message).startsWith("EMAIL awa@example.com "));
    }

    @Test
    void theReadyAccountIsMailedWhenThereIsAnEmail() {
        createOrder("CI", "XOF", "awa@example.com");

        handleReady("{\"shopCountry\":\"CI\",\"merchant\":{\"phone\":\"+2250700000002\"}}");

        assertThat(toMerchant())
                .singleElement()
                .satisfies(message -> assertThat(message).startsWith("EMAIL awa@example.com "));
    }

    @Test
    void aReadyAccountWithoutAnyContactSendsNothing() {
        handleReady("{\"shopCountry\":\"CI\"}");

        assertThat(toMerchant()).isEmpty();
    }
}
