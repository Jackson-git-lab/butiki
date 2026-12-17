package ci.butiki.identity.web;

import static org.assertj.core.api.Assertions.assertThat;

import ci.butiki.identity.TestcontainersConfiguration;
import ci.butiki.identity.account.Account;
import ci.butiki.identity.account.AccountRepository;
import ci.butiki.identity.account.Role;
import ci.butiki.identity.account.ShopMembership;
import ci.butiki.identity.account.ShopMembershipRepository;
import ci.butiki.identity.token.AccessTokens;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;

/** Commerce enregistre le créateur d'une boutique comme propriétaire. */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "butiki.internal.token=secret-de-test",
            "butiki.shops.max-owned-per-account=2",
            "butiki.jwt.issuer=https://api.butiki.test",
            "butiki.security.issuer=https://api.butiki.test"
        })
@Import(TestcontainersConfiguration.class)
class InternalShopControllerTest {

    @LocalServerPort
    int port;

    @Autowired
    AccountRepository accounts;

    @Autowired
    ShopMembershipRepository memberships;

    @Autowired
    AccessTokens accessTokens;

    private final HttpClient http = HttpClient.newHttpClient();

    @Test
    void theCreatorBecomesOwnerAndRepeatingIsHarmless() throws Exception {
        Account account = newAccount();
        UUID shopId = UUID.randomUUID();

        assertThat(claim(shopId, account, "secret-de-test").statusCode()).isEqualTo(204);
        assertThat(claim(shopId, account, "secret-de-test").statusCode()).isEqualTo(204);

        assertThat(memberships.findByIdShopIdOrderByCreatedAt(shopId))
                .singleElement()
                .satisfies(m -> {
                    assertThat(m.accountId()).isEqualTo(account.id());
                    assertThat(m.role()).isEqualTo(Role.SHOP_OWNER);
                });
    }

    @Test
    void refusesWithoutTheInternalSecret() throws Exception {
        Account account = newAccount();
        UUID shopId = UUID.randomUUID();

        assertThat(claim(shopId, account, null).statusCode()).isEqualTo(403);
        assertThat(claim(shopId, account, "mauvais").statusCode()).isEqualTo(403);
        assertThat(memberships.findByIdShopIdOrderByCreatedAt(shopId)).isEmpty();
    }

    @Test
    void refusesAShopThatAlreadyHasAnotherOwner() throws Exception {
        UUID shopId = UUID.randomUUID();
        claim(shopId, newAccount(), "secret-de-test");

        HttpResponse<String> response = claim(shopId, newAccount(), "secret-de-test");

        assertThat(response.statusCode()).isEqualTo(409);
        assertThat(response.body()).contains("\"code\":\"shop.already-owned\"");
    }

    @Test
    void limitsTheNumberOfShopsPerAccount() throws Exception {
        Account account = newAccount();
        memberships.save(ShopMembership.owner(UUID.randomUUID(), account.id()));
        memberships.save(ShopMembership.owner(UUID.randomUUID(), account.id()));

        HttpResponse<String> response = claim(UUID.randomUUID(), account, "secret-de-test");

        assertThat(response.statusCode()).isEqualTo(409);
        assertThat(response.body()).contains("\"code\":\"shop.limit-reached\"");
    }

    @Test
    void requiresTheUserToken() throws Exception {
        HttpRequest request = HttpRequest.newBuilder(uri(UUID.randomUUID()))
                .header(InternalShopController.TOKEN_HEADER, "secret-de-test")
                .PUT(HttpRequest.BodyPublishers.noBody())
                .build();

        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());

        // Sans « Authorization: Bearer », la requête est traitée comme venant d'un navigateur : la protection CSRF
        // la refuse avant même de chercher un jeton d'accès.
        assertThat(response.statusCode()).isEqualTo(403);
        assertThat(response.body()).contains("\"code\":\"auth.csrf\"");
    }

    private HttpResponse<String> claim(UUID shopId, Account account, String internalToken) throws Exception {
        String accessToken = accessTokens
                .issue(account, UUID.randomUUID(), Optional.empty(), Instant.now())
                .value();
        HttpRequest.Builder request = HttpRequest.newBuilder(uri(shopId))
                .header("Authorization", "Bearer " + accessToken)
                .PUT(HttpRequest.BodyPublishers.noBody());
        if (internalToken != null) {
            request.header(InternalShopController.TOKEN_HEADER, internalToken);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(UUID shopId) {
        return URI.create("http://localhost:" + port + "/internal/shops/" + shopId + "/owner");
    }

    private Account newAccount() {
        long number = ThreadLocalRandom.current().nextLong(10_000_000L, 99_999_999L);
        return accounts.save(Account.withPhone("+22507" + number));
    }
}
