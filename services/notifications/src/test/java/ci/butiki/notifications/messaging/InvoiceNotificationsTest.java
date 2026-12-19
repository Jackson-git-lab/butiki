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

/** Message « votre facture est disponible » : e-mail au commerçant, jamais de SMS ni de lien vers le PDF. */
class InvoiceNotificationsTest extends RabbitTestSupport {

    private final UUID shopId = UUID.randomUUID();

    @Autowired
    TemplateCatalog templates;

    @Autowired
    JsonMapper json;

    private List<String> queued() {
        return jdbc.query("""
                        select recipient_role, recipient, channel, template, locale, variables::text as variables
                        from notifications.outgoing_messages
                        where template = 'merchant-invoice-issued'
                        order by created_at
                        """, (rs, row) -> {
            var variables = json.readValue(rs.getString("variables"), new TypeReference<Map<String, String>>() {});
            var mail = templates.mail(rs.getString("template"), rs.getString("locale"), variables);
            return rs.getString("recipient_role") + " " + rs.getString("channel") + " " + rs.getString("recipient")
                    + " [" + mail.subject() + "] " + mail.body();
        });
    }

    private String invoice(UUID eventId, String country, String merchant) {
        return envelope(eventId, "commerce.subscription.invoice-issued", 1, shopId)
                .formatted("""
                        {"invoiceId":"%s","number":"BTK-2026-000142","totalAmount":6000,"currency":"XOF",\
                        "periodStart":"2026-12-03T10:00:00Z","periodEnd":"2027-01-02T10:00:00Z",\
                        "country":"%s","shopName":"Chez Awa"%s}""".formatted(UUID.randomUUID(), country, merchant));
    }

    private static final String WITH_EMAIL =
            ",\"merchant\":{\"phone\":\"+2250700000001\",\"email\":\"awa@example.com\"}";
    private static final String PHONE_ONLY = ",\"merchant\":{\"phone\":\"+2250700000001\"}";

    private void send(String body) {
        rabbit.send(
                "butiki.commerce",
                "commerce.subscription.invoice-issued",
                new Message(body.getBytes(StandardCharsets.UTF_8)));
    }

    private void handle(String body, String outcome) {
        var counter = meters.counter("butiki.notifications.events", "queue", INVOICE_QUEUE, "outcome", outcome);
        double before = counter.count();
        send(body);
        await().atMost(Duration.ofSeconds(20))
                .untilAsserted(() -> assertThat(counter.count()).isEqualTo(before + 1));
    }

    @Test
    void anInvoiceIsAnnouncedByEmailWithNumberAmountAndPeriod() {
        handle(invoice(UUID.randomUUID(), "CI", WITH_EMAIL), "processed");

        assertThat(queued())
                .singleElement()
                .satisfies(message -> assertThat(message)
                        .startsWith(
                                "MERCHANT EMAIL awa@example.com [Butiki : votre facture BTK-2026-000142 est disponible]")
                        .contains("6 000 FCFA", "3 décembre 2026", "2 janvier 2027")
                        .contains("pro.butiki.ci/#/offres")
                        .doesNotContain(".pdf"));
    }

    @Test
    void theMessageFollowsTheLanguageOfTheShopCountry() {
        handle(invoice(UUID.randomUUID(), "GM", WITH_EMAIL), "processed");

        assertThat(queued())
                .singleElement()
                .satisfies(message -> assertThat(message).contains("is available"));
    }

    @Test
    void withoutEmailNothingIsSent() {
        handle(invoice(UUID.randomUUID(), "CI", PHONE_ONLY), "processed");

        assertThat(queued()).isEmpty();
    }

    @Test
    void theSameInvoiceEventGivesOneMessage() {
        String body = invoice(UUID.randomUUID(), "CI", WITH_EMAIL);
        var duplicates = meters.counter("butiki.notifications.events", "queue", INVOICE_QUEUE, "outcome", "duplicate");
        double before = duplicates.count();

        send(body);
        send(body);

        await().atMost(Duration.ofSeconds(20))
                .untilAsserted(() -> assertThat(duplicates.count()).isEqualTo(before + 1));
        assertThat(queued()).hasSize(1);
    }

    @Test
    void anInvoiceWithoutNumberEndsInTheDeadLetterQueue() {
        send(invoice(UUID.randomUUID(), "CI", WITH_EMAIL).replace("\"number\":\"BTK-2026-000142\",", ""));

        assertThat(rabbit.receive(INVOICE_DEAD_QUEUE, 20_000)).isNotNull();
        assertThat(queued()).isEmpty();
    }
}
