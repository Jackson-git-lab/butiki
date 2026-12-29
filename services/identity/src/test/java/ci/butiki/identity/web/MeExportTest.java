package ci.butiki.identity.web;

import static org.assertj.core.api.Assertions.assertThat;

import ci.butiki.identity.TestcontainersConfiguration;
import ci.butiki.identity.account.Account;
import ci.butiki.identity.account.AccountRepository;
import ci.butiki.identity.account.ShopMembership;
import ci.butiki.identity.account.ShopMembershipRepository;
import ci.butiki.identity.mail.MailSender;
import ci.butiki.identity.sms.SmsSender;
import ci.butiki.identity.token.AccessTokens;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Export des données d'un compte, et ce qu'Identité donne aux autres services pour composer le leur. */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"butiki.internal.token=secret-de-test", "butiki.sms.provider=test", "butiki.mail.provider=test"})
@Import({TestcontainersConfiguration.class, MeExportTest.Captured.class})
class MeExportTest {

    @TestConfiguration(proxyBeanMethods = false)
    static class Captured {
        static final List<String> MAIL = Collections.synchronizedList(new ArrayList<>());

        @Bean
        SmsSender capturingSmsSender() {
            return (phone, text) -> {};
        }

        @Bean
        MailSender capturingMailSender() {
            return (to, subject, text) -> MAIL.add(to);
        }
    }

    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = JsonMapper.builder().build();

    @Value("${local.server.port}")
    int port;

    @Autowired
    StringRedisTemplate redis;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    AccountRepository accounts;

    @Autowired
    ShopMembershipRepository memberships;

    @Autowired
    AccessTokens accessTokens;

    private Account account;

    @BeforeEach
    void clean() {
        redis.delete(redis.keys("*"));
        jdbc.update("delete from identity.accounts");
        Captured.MAIL.clear();
        Account awa = Account.withEmail("awa@example.com");
        awa.markEmailVerified(Instant.now());
        // Numéro saisi mais jamais vérifié.
        awa.changePhone("+2250701020304");
        account = accounts.save(awa);
    }

    private HttpResponse<String> get(String path, Account as, Instant authTime, String internalToken) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
        if (as != null) {
            String token = accessTokens
                    .issue(as, UUID.randomUUID(), Optional.empty(), authTime)
                    .value();
            request.header("Authorization", "Bearer " + token);
        }
        if (internalToken != null) {
            request.header(InternalShopController.TOKEN_HEADER, internalToken);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> export(Account as) throws Exception {
        return get("/me/export", as, Instant.now(), null);
    }

    private HttpResponse<String> subject(String part, String internalToken) throws Exception {
        return get("/internal/me/subject?part=" + part, account, Instant.now(), internalToken);
    }

    @Test
    void exportsOnlyTheSignedInAccount() throws Exception {
        UUID shopId = UUID.randomUUID();
        memberships.save(ShopMembership.owner(shopId, account.id()));
        Account other = accounts.save(Account.withEmail("autre@example.com"));
        memberships.save(ShopMembership.owner(UUID.randomUUID(), other.id()));

        var response = export(account);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Cache-Control")).hasValue("no-store");
        JsonNode body = json.readTree(response.body());
        assertThat(body.get("account").get("email").asString()).isEqualTo("awa@example.com");
        assertThat(body.get("account").get("phoneVerified").asBoolean()).isFalse();
        assertThat(body.get("shops")).hasSize(1);
        assertThat(body.get("shops").get(0).get("shopId").asString()).isEqualTo(shopId.toString());
        assertThat(response.body()).doesNotContain("autre@example.com", "tokenHash", "ipHash");
        assertThat(Captured.MAIL).containsExactly("awa@example.com");
    }

    @Test
    void theSubjectCarriesVerifiedContactsOnly() throws Exception {
        UUID shopId = UUID.randomUUID();
        memberships.save(ShopMembership.owner(shopId, account.id()));
        memberships.save(ShopMembership.staff(UUID.randomUUID(), account.id()));

        var response = subject("ORDERS", "secret-de-test");

        assertThat(response.statusCode()).isEqualTo(200);
        JsonNode body = json.readTree(response.body());
        assertThat(body.get("email").asString()).isEqualTo("awa@example.com");
        assertThat(body.path("phone").isNull() || body.path("phone").isMissingNode())
                .isTrue();
        assertThat(body.get("ownedShopIds")).hasSize(1);
        assertThat(body.get("ownedShopIds").get(0).asString()).isEqualTo(shopId.toString());
    }

    @Test
    void theSubjectNeedsTheInternalSecretAndARecentAuthentication() throws Exception {
        assertThat(subject("ORDERS", null).statusCode()).isEqualTo(403);
        assertThat(subject("ORDERS", "mauvais").statusCode()).isEqualTo(403);
        var old = get(
                "/internal/me/subject?part=ORDERS",
                account,
                Instant.now().minus(Duration.ofHours(1)),
                "secret-de-test");
        assertThat(old.body()).contains("auth.reauthentication-required");
        assertThat(Captured.MAIL).isEmpty();
    }

    @Test
    void refusesAnOldAuthenticationAndAnonymousCallers() throws Exception {
        var old = get("/me/export", account, Instant.now().minus(Duration.ofMinutes(11)), null);

        assertThat(old.statusCode()).isEqualTo(403);
        assertThat(old.body()).contains("auth.reauthentication-required");
        assertThat(export(null).statusCode()).isEqualTo(401);
    }

    @Test
    void asksForTheSecondFactorWhenItIsOn() throws Exception {
        jdbc.update(
                "insert into identity.totp_credentials (account_id, secret_ciphertext, key_version, confirmed_at)"
                        + " values (?, ?, 1, now())",
                account.id(),
                new byte[48]);

        var response = export(account);

        assertThat(response.statusCode()).isEqualTo(403);
        assertThat(response.body()).contains("\"code\":\"mfa.required\"");
        assertThat(subject("PAYMENTS", "secret-de-test").body()).contains("\"code\":\"mfa.required\"");
    }

    @Test
    void allowsFiveExportsADayForEachPart() throws Exception {
        for (int i = 0; i < 5; i++) {
            assertThat(export(account).statusCode()).isEqualTo(200);
        }

        var refused = export(account);

        assertThat(refused.statusCode()).isEqualTo(429);
        assertThat(refused.body()).contains("\"code\":\"privacy.export-limit\"", "retryAfterSeconds");
        assertThat(refused.headers().firstValue("Retry-After")).isPresent();
        // Chaque partie a son compteur, et chaque export du compte a son avis.
        assertThat(subject("ORDERS", "secret-de-test").statusCode()).isEqualTo(200);
        assertThat(Captured.MAIL).hasSize(5);
    }

    @Test
    void aPartRequestedAloneIsAnnouncedToo() throws Exception {
        assertThat(subject("ORDERS", "secret-de-test").statusCode()).isEqualTo(200);
        assertThat(subject("PAYMENTS", "secret-de-test").statusCode()).isEqualTo(200);

        assertThat(Captured.MAIL).containsExactly("awa@example.com");
    }
}
