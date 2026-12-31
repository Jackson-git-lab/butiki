package ci.butiki.identity.privacy;

import static org.assertj.core.api.Assertions.assertThat;

import ci.butiki.identity.Csrf;
import ci.butiki.identity.TestcontainersConfiguration;
import ci.butiki.identity.account.Account;
import ci.butiki.identity.account.AccountRepository;
import ci.butiki.identity.mail.MailSender;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/** RabbitMQ arrêté : la connexion reste possible, le service reste sain et l'événement attend dans l'outbox. */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "butiki.mail.provider=test",
            "butiki.sms.provider=journal",
            "butiki.privacy.deletion-enabled=true",
            "butiki.outbox.enabled=true",
            "butiki.identity.consumers.enabled=true",
            "spring.rabbitmq.port=1"
        })
@Import({TestcontainersConfiguration.class, BrokerDownTest.Captured.class})
class BrokerDownTest {

    @TestConfiguration(proxyBeanMethods = false)
    static class Captured {
        static final List<String> SUBJECTS = Collections.synchronizedList(new ArrayList<>());

        @Bean
        MailSender capturingMailSender() {
            return (to, subject, text) -> SUBJECTS.add(subject);
        }
    }

    private final HttpClient http = HttpClient.newHttpClient();

    @Value("${local.server.port}")
    int port;

    @Autowired
    AccountDeletions deletions;

    @Autowired
    AccountRepository accounts;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void signingInStillWorks() throws Exception {
        Account pending = Account.withEmail("en-cours@example.com");
        pending.markEmailVerified(Instant.now());
        pending = accounts.save(pending);
        deletions.request(pending.id());
        jdbc.update("update identity.privacy_requests set execute_at = now() where account_id = ?", pending.id());
        deletions.advance();
        Thread.sleep(2_500);

        assertThat(jdbc.queryForObject(
                        "select count(*) from identity.outbox_events where published_at is null", Integer.class))
                .isPositive();
        Captured.SUBJECTS.clear();
        assertThat(post("/auth/email", "{\"email\":\"panne@example.com\"}").statusCode())
                .isEqualTo(202);
        Matcher code = Pattern.compile("\\b(\\d{6})\\b").matcher(Captured.SUBJECTS.getLast());
        assertThat(code.find()).isTrue();
        var signedIn =
                post("/auth/email/verify", "{\"email\":\"panne@example.com\",\"code\":\"" + code.group(1) + "\"}");
        assertThat(signedIn.statusCode()).as(signedIn.body()).isEqualTo(200);
        var health = http.send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/actuator/health"))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(health.body()).contains("\"status\":\"UP\"");
    }

    private HttpResponse<String> post(String path, String body) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .header("X-Client-Ip", "198.51.100.9")
                .header("Cookie", Csrf.COOKIE)
                .header(Csrf.HEADER, Csrf.TOKEN)
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }
}
