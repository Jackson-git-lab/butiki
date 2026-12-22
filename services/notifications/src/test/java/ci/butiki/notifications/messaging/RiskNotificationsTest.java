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

/** Alerte de risque : e-mail au commerçant, jamais de SMS, une seule fois par événement, sans donnée de personne. */
class RiskNotificationsTest extends RabbitTestSupport {

    private final UUID shopId = UUID.randomUUID();

    @Autowired
    TemplateCatalog templates;

    @Autowired
    JsonMapper json;

    private void contact(String phone, String email, String country) {
        jdbc.update(
                "insert into notifications.merchant_contacts (shop_id, phone, email, shop_country) values (?, ?, ?, ?)",
                shopId,
                phone,
                email,
                country);
    }

    private List<String> queued() {
        return jdbc.query(
                """
                        select recipient_role, recipient, channel, template, locale, variables::text as variables
                        from notifications.outgoing_messages
                        where template like 'merchant-risk-%'
                        order by created_at
                        """,
                (rs, row) -> {
                    var variables =
                            json.readValue(rs.getString("variables"), new TypeReference<Map<String, String>>() {});
                    var mail = templates.mail(rs.getString("template"), rs.getString("locale"), variables);
                    return rs.getString("recipient_role") + " " + rs.getString("channel") + " "
                            + rs.getString("recipient") + " " + rs.getString("template") + " [" + mail.subject() + "] "
                            + mail.body();
                });
    }

    private String flagged(UUID eventId, String level, boolean held) {
        return envelope(eventId, "payments.risk.flagged", 1, shopId).formatted("""
                        {"caseId":"%s","level":"%s","subjectType":"ORDER","orderId":"%s","score":85,\
                        "rules":["AMOUNT_MISMATCH"],"held":%s%s}""".formatted(
                        UUID.randomUUID(),
                        level,
                        UUID.randomUUID(),
                        held,
                        held ? ",\"holdUntil\":\"2027-01-02T10:00:00Z\"" : ""));
    }

    private void send(String body) {
        rabbit.send("butiki.payments", "payments.risk.flagged", new Message(body.getBytes(StandardCharsets.UTF_8)));
    }

    private void handle(String body, String outcome) {
        var counter = meters.counter("butiki.notifications.events", "queue", RISK_QUEUE, "outcome", outcome);
        double before = counter.count();
        send(body);
        await().atMost(Duration.ofSeconds(20))
                .untilAsserted(() -> assertThat(counter.count()).isEqualTo(before + 1));
    }

    @Test
    void aHeldAlertSaysUntilWhenByEmailOnly() {
        contact("+2250700000001", "awa@example.com", "CI");

        handle(flagged(UUID.randomUUID(), "REVIEW", true), "processed");

        assertThat(queued())
                .singleElement()
                .satisfies(message -> assertThat(message)
                        .startsWith("MERCHANT EMAIL awa@example.com merchant-risk-held")
                        .contains("retenus pour vérification", "2027")
                        .doesNotContain("+225"));
    }

    @Test
    void anAlertWithoutHoldIsAPlainNoticeInTheLanguageOfTheShop() {
        contact(null, "awa@example.com", "GM");

        handle(flagged(UUID.randomUUID(), "MERCHANT", false), "processed");

        assertThat(queued())
                .singleElement()
                .satisfies(message -> assertThat(message)
                        .contains("merchant-risk-notice", "unusual activity")
                        .doesNotContain("EMAIL awa@example.com merchant-risk-held"));
    }

    @Test
    void withoutEmailNothingIsSentEvenWithAPhone() {
        contact("+2250700000001", null, "CI");

        handle(flagged(UUID.randomUUID(), "REVIEW", true), "processed");

        assertThat(queued()).isEmpty();
    }

    @Test
    void theSameEventGivesOneMessage() {
        contact(null, "awa@example.com", "CI");
        String body = flagged(UUID.randomUUID(), "REVIEW", true);
        var duplicates = meters.counter("butiki.notifications.events", "queue", RISK_QUEUE, "outcome", "duplicate");
        double before = duplicates.count();

        send(body);
        send(body);

        await().atMost(Duration.ofSeconds(20))
                .untilAsserted(() -> assertThat(duplicates.count()).isEqualTo(before + 1));
        assertThat(queued()).hasSize(1);
    }

    @Test
    void anUnknownLevelEndsInTheDeadLetterQueue() {
        contact(null, "awa@example.com", "CI");

        send(flagged(UUID.randomUUID(), "LOG", false));

        assertThat(rabbit.receive(RISK_DEAD_QUEUE, 20_000)).isNotNull();
        assertThat(queued()).isEmpty();
    }
}
