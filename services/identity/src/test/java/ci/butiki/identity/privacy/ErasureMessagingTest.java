package ci.butiki.identity.privacy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import ci.butiki.identity.TestcontainersConfiguration;
import ci.butiki.identity.account.Account;
import ci.butiki.identity.account.AccountRepository;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.rabbitmq.RabbitMQContainer;

/** Avec un vrai RabbitMQ : l'outbox publie la demande, et la réponse de Commerce, livrée deux fois, est appliquée. */
@SpringBootTest(
        properties = {
            "butiki.privacy.deletion-enabled=true",
            "butiki.outbox.enabled=true",
            "butiki.identity.consumers.enabled=true"
        })
@Import({TestcontainersConfiguration.class, ErasureMessagingTest.Broker.class})
class ErasureMessagingTest {

    @TestConfiguration(proxyBeanMethods = false)
    static class Broker {
        @Bean
        @ServiceConnection
        RabbitMQContainer rabbitmq() {
            return new RabbitMQContainer("rabbitmq:4.2-alpine").withStartupTimeout(Duration.ofMinutes(3));
        }
    }

    @Autowired
    AccountDeletions deletions;

    @Autowired
    AccountRepository accounts;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    RabbitTemplate rabbit;

    @Test
    void theRequestLeavesAndTheAnswerDeletesTheAccount() {
        Account account = accounts.save(Account.withEmail("messages@example.com"));
        deletions.request(account.id());
        jdbc.update("update identity.privacy_requests set execute_at = now() where account_id = ?", account.id());
        deletions.advance();
        await().atMost(Duration.ofSeconds(20))
                .untilAsserted(() -> assertThat(jdbc.queryForObject(
                                "select count(*) from identity.outbox_events where published_at is not null",
                                Integer.class))
                        .isPositive());
        UUID requestId = jdbc.queryForObject(
                "select id from identity.privacy_requests where account_id = ?", UUID.class, account.id());

        String body = """
                {"id":"%s","type":"commerce.account.erasure-processed","version":1,"occurredAt":"%s",\
                "shopId":"00000000-0000-0000-0000-000000000000","correlationId":"c-1",\
                "data":{"requestId":"%s","accountId":"%s","outcome":"DONE","reasons":[],"bannedMerchant":false}}\
                """.formatted(UUID.randomUUID(), Instant.now(), requestId, account.id());
        var message = new Message(body.getBytes(StandardCharsets.UTF_8));
        rabbit.send("butiki.commerce", "commerce.account.erasure-processed", message);
        rabbit.send("butiki.commerce", "commerce.account.erasure-processed", message);

        await().atMost(Duration.ofSeconds(20))
                .untilAsserted(() -> assertThat(accounts.findById(account.id())).isEmpty());
        assertThat(jdbc.queryForObject(
                        "select status from identity.privacy_requests where id = ?", String.class, requestId))
                .isEqualTo("COMPLETED");
    }
}
