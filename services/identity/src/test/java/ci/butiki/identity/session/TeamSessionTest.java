package ci.butiki.identity.session;

import static org.assertj.core.api.Assertions.assertThat;

import ci.butiki.identity.Csrf;
import ci.butiki.identity.TestcontainersConfiguration;
import ci.butiki.identity.account.ShopMembership;
import ci.butiki.identity.account.ShopMembershipRepository;
import ci.butiki.identity.account.StaffProfile;
import ci.butiki.identity.sms.SmsSender;
import java.net.HttpCookie;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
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
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** Employés : droits portés par le jeton, changement de boutique, péremption après un retrait. */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "butiki.sms.provider=test",
            "butiki.jwt.issuer=https://api.butiki.test",
            "butiki.security.issuer=https://api.butiki.test"
        })
@Import({TestcontainersConfiguration.class, TeamSessionTest.CapturedSms.class})
class TeamSessionTest {

    private static final String PHONE = "+2250701020305";
    private static final Pattern CODE = Pattern.compile("\\b(\\d{6})\\b");

    @TestConfiguration(proxyBeanMethods = false)
    static class CapturedSms {
        static final List<String> SENT = new ArrayList<>();

        @Bean
        SmsSender capturingSmsSender() {
            return (phone, text) -> SENT.add(text);
        }
    }

    private final HttpClient http = HttpClient.newHttpClient();
    private final ObjectMapper json = new ObjectMapper();
    private final UUID workplace = UUID.randomUUID();
    private final UUID ownShop = UUID.randomUUID();

    @Value("${local.server.port}")
    int port;

    @Autowired
    StringRedisTemplate redis;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    ShopMembershipRepository memberships;

    @Autowired
    TransactionTemplate transaction;

    @Autowired
    StaleTokens staleTokens;

    private UUID accountId;
    private String access;
    private String refresh;

    @BeforeEach
    void signIn() throws Exception {
        redis.delete(redis.keys("*"));
        jdbc.update("delete from identity.accounts");
        CapturedSms.SENT.clear();

        post("/auth/otp", null, "{\"phone\":\"" + PHONE + "\"}");
        Matcher code = CODE.matcher(CapturedSms.SENT.getLast());
        assertThat(code.find()).isTrue();
        var response =
                post("/auth/otp/verify", null, "{\"phone\":\"%s\",\"code\":\"%s\"}".formatted(PHONE, code.group(1)));
        accountId =
                UUID.fromString(json.readTree(response.body()).get("accountId").asString());
        read(response);
    }

    @Test
    void anEmployeeTokenCarriesThePermissionsOfTheProfileAndLastsFiveMinutes() throws Exception {
        memberships.save(ShopMembership.staff(workplace, accountId, StaffProfile.SELLER, "Chez Awa"));

        read(post("/auth/refresh", refresh, ""));

        Jwt jwt = decode();
        assertThat(jwt.getClaimAsStringList("roles")).containsExactly("CUSTOMER", "SHOP_STAFF");
        assertThat(jwt.getClaimAsStringList("shop_permissions")).containsExactly("ORDERS", "CATALOG");
        assertThat(jwt.getExpiresAt()).isEqualTo(jwt.getIssuedAt().plusSeconds(300));
        assertThat(get("/me").get("shopPermissions")).hasSize(2);
    }

    @Test
    void anEmployeeWithoutProfileHasNoPermission() throws Exception {
        memberships.save(ShopMembership.staff(workplace, accountId));

        read(post("/auth/refresh", refresh, ""));

        assertThat(decode().getClaimAsStringList("shop_permissions")).isEmpty();
    }

    @Test
    void switchingShopGivesTheRightsOfThatShop() throws Exception {
        memberships.save(ShopMembership.owner(ownShop, accountId));
        memberships.save(ShopMembership.staff(workplace, accountId, StaffProfile.ORDER_PREPARER, "Chez Awa"));
        read(post("/auth/refresh", refresh, ""));
        assertThat(decode().getClaims()).doesNotContainKey("shop_permissions");

        var switched = post("/auth/shop", refresh, "{\"shopId\":\"" + workplace + "\"}");

        assertThat(switched.statusCode()).isEqualTo(200);
        read(switched);
        assertThat(decode().getClaimAsString("shop_id")).isEqualTo(workplace.toString());
        assertThat(decode().getClaimAsStringList("shop_permissions")).containsExactly("ORDERS");
        read(post("/auth/refresh", refresh, ""));
        assertThat(decode().getClaimAsString("shop_id"))
                .as("le choix survit au renouvellement")
                .isEqualTo(workplace.toString());

        JsonNode shops = get("/me/shops");
        assertThat(shops).hasSize(2);
        assertThat(shops.get(0).get("role").asString()).isEqualTo("SHOP_OWNER");
        assertThat(shops.get(1).get("shopName").asString()).isEqualTo("Chez Awa");
        assertThat(shops.get(1).get("profile").asString()).isEqualTo("ORDER_PREPARER");
    }

    @Test
    void anotherShopIsRefusedWithoutConsumingTheRefreshToken() throws Exception {
        var refused = post("/auth/shop", refresh, "{\"shopId\":\"" + UUID.randomUUID() + "\"}");

        assertThat(refused.statusCode()).isEqualTo(403);
        assertThat(refused.body()).contains("shop.not-member");
        assertThat(refused.headers().allValues("Set-Cookie")).noneMatch(c -> c.startsWith("butiki_"));
        assertThat(post("/auth/refresh", refresh, "").statusCode()).isEqualTo(200);
    }

    @Test
    void withoutTheSecondFactorNoShopIsGiven() throws Exception {
        memberships.save(ShopMembership.staff(workplace, accountId, StaffProfile.MANAGER, "Chez Awa"));
        jdbc.update(
                "insert into identity.totp_credentials (account_id, secret_ciphertext, key_version, confirmed_at)"
                        + " values (?, decode(repeat('00', 48), 'hex'), 1, now())",
                accountId);

        read(post("/auth/shop", refresh, "{\"shopId\":\"" + workplace + "\"}"));

        assertThat(decode().getClaims()).doesNotContainKeys("shop_id", "shop_permissions");
        assertThat(get("/me/shops")).isEmpty();
    }

    @Test
    void aRenewalRunningDuringARemovalDoesNotKeepTheOldRights() throws Exception {
        memberships.save(ShopMembership.staff(workplace, accountId, StaffProfile.SELLER, "Chez Awa"));

        var renewal = transaction.execute(status -> {
            jdbc.queryForList("select 1 from identity.shop_memberships where account_id = ? for update", accountId);
            var pending = CompletableFuture.supplyAsync(() -> {
                try {
                    return post("/auth/refresh", refresh, "");
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            });
            // Le renouvellement attend le verrou du retrait.
            sleep();
            assertThat(pending).isNotDone();
            jdbc.update("delete from identity.shop_memberships where account_id = ?", accountId);
            return pending;
        });
        read(renewal.get(30, TimeUnit.SECONDS));

        assertThat(decode().getClaims()).doesNotContainKey("shop_id");
    }

    @Test
    void markingStaleTokensKeepsTheSessionOpen() throws Exception {
        long before = Instant.now().getEpochSecond();

        assertThat(staleTokens.mark(accountId)).isTrue();

        String key = StaleTokens.PREFIX + accountId;
        assertThat(Long.parseLong(redis.opsForValue().get(key))).isBetween(before, before + 5);
        assertThat(redis.getExpire(key, TimeUnit.SECONDS)).isBetween(890L, 900L);
        assertThat(post("/auth/refresh", refresh, "").statusCode()).isEqualTo(200);
    }

    private static void sleep() {
        try {
            Thread.sleep(1500);
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }

    private void read(HttpResponse<String> response) {
        assertThat(response.statusCode()).isEqualTo(200);
        var cookies = response.headers().allValues("Set-Cookie").stream()
                .flatMap(c -> HttpCookie.parse(c).stream())
                .collect(Collectors.toMap(HttpCookie::getName, HttpCookie::getValue));
        access = cookies.get("butiki_access");
        refresh = cookies.get("butiki_refresh");
    }

    private Jwt decode() {
        return NimbusJwtDecoder.withJwkSetUri("http://localhost:" + port + "/.well-known/jwks.json")
                .build()
                .decode(access);
    }

    private JsonNode get(String path) throws Exception {
        var request = HttpRequest.newBuilder(uri(path)).header("Authorization", "Bearer " + access);
        var response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).isEqualTo(200);
        return json.readTree(response.body());
    }

    private HttpResponse<String> post(String path, String refreshToken, String body) throws Exception {
        var request = HttpRequest.newBuilder(uri(path))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body));
        request.header(Csrf.HEADER, Csrf.TOKEN)
                .header(
                        "Cookie",
                        refreshToken == null ? Csrf.cookies() : Csrf.cookies("butiki_refresh=" + refreshToken));
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }
}
