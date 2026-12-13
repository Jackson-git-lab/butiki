package ci.butiki.commerce.orders;

import static org.assertj.core.api.Assertions.assertThat;

import ci.butiki.commerce.TestcontainersConfiguration;
import ci.butiki.commerce.shop.SellerLegalInfo;
import ci.butiki.commerce.shop.Shop;
import ci.butiki.commerce.shop.ShopCategory;
import ci.butiki.commerce.shop.ShopRepository;
import ci.butiki.commerce.shop.ShopTemplate;
import ci.butiki.commerce.tenancy.Country;
import ci.butiki.commerce.tenancy.ShopContext;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/** {@code payments.account.changed} reçu de RabbitMQ, avec PostgreSQL réel. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class OnlinePaymentStatusTest {

    @Autowired
    RabbitTemplate rabbit;

    @Autowired
    OnlinePaymentStatuses statuses;

    @Autowired
    ShopRepository shops;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    TransactionTemplate transactions;

    @Test
    void aShopThatBecomesReadyIsAnnouncedOnce() {
        UUID shop = UUID.randomUUID();
        Shop created = new Shop(
                shop,
                "essai-" + shop.toString().substring(24),
                "Chez Awa",
                ShopCategory.FOOD,
                ShopTemplate.GROCERY,
                Country.CI,
                UUID.randomUUID());
        created.changeLegal(new SellerLegalInfo(
                "Awa Koné", "Cocody Riviera 2, Abidjan", "awa@example.com", "+2250712345678", null, null, null, true));
        ShopContext.run(shop, () -> shops.saveAndFlush(created));
        Instant now = Instant.parse("2026-12-12T10:00:00Z");

        statuses.apply(shop, OnlinePaymentStatus.PENDING, now);
        statuses.apply(shop, OnlinePaymentStatus.READY, now.plusSeconds(60));
        statuses.apply(shop, OnlinePaymentStatus.READY, now.plusSeconds(60));

        List<String> announced = ShopContext.run(
                shop,
                () -> transactions.execute(tx -> jdbc.queryForList(
                        "select payload::text from orders.outbox_events where shop_id = ? and type = ?",
                        String.class,
                        shop,
                        "commerce.shop.payment-ready")));
        assertThat(announced).singleElement().asString().contains("shopCountry", "+2250712345678", "awa@example.com");
    }

    @Test
    void statusFollowsTheNewestEventOfTheShop() throws Exception {
        UUID shop = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        Instant now = Instant.parse("2026-12-12T10:00:00Z");
        assertThat(statuses.of(shop)).isEqualTo(OnlinePaymentStatus.NONE);

        publish(shop, "READY", now);
        await(() -> statuses.of(shop) == OnlinePaymentStatus.READY);

        // Un message plus ancien, arrivé après, ne change rien ; le suivant sert de repère de traitement.
        publish(shop, "PENDING", now.minusSeconds(60));
        publish(other, "PENDING", now);
        await(() -> statuses.of(other) == OnlinePaymentStatus.PENDING);
        assertThat(statuses.of(shop)).isEqualTo(OnlinePaymentStatus.READY);

        publish(shop, "SUSPENDED", now.plusSeconds(60));
        await(() -> statuses.of(shop) == OnlinePaymentStatus.SUSPENDED);
    }

    private void publish(UUID shopId, String status, Instant occurredAt) {
        String envelope = """
                {"id":"%s","type":"payments.account.changed","version":1,"occurredAt":"%s","shopId":"%s",
                 "correlationId":"test","data":{"status":"%s"}}""".formatted(UUID.randomUUID(), occurredAt, shopId, status);
        rabbit.send(
                "butiki.payments",
                "payments.account.changed",
                new Message(envelope.getBytes(StandardCharsets.UTF_8), new MessageProperties()));
    }

    private static void await(BooleanSupplier condition) throws InterruptedException {
        Instant deadline = Instant.now().plus(Duration.ofSeconds(20));
        while (!condition.getAsBoolean()) {
            assertThat(Instant.now()).isBefore(deadline);
            Thread.sleep(100);
        }
    }
}
