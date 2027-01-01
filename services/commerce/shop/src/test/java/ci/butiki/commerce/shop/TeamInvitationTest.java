package ci.butiki.commerce.shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ci.butiki.commerce.tenancy.PlanLimits;
import ci.butiki.commerce.tenancy.ShopContext;
import ci.butiki.commerce.tenancy.TeamNotInPlanException;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.ObjectMapper;

/** L'invitation : offre vérifiée dans Commerce, puis Identité, contre un petit serveur HTTP local. */
class TeamInvitationTest {

    private final UUID shopId = UUID.randomUUID();
    private final ShopReads reads = mock(ShopReads.class);
    private final PlanLimits plans = mock(PlanLimits.class);
    private final AtomicReference<String> received = new AtomicReference<>();
    private final AtomicReference<String> secret = new AtomicReference<>();
    private volatile int status = 201;
    private volatile String body = "{\"invitationId\":\"0193a8f2-7c1e-7d4a-9b1c-aaaaaaaaaaaa\",\"link\":\"l\","
            + "\"expiresAt\":\"2027-01-07T00:00:00Z\",\"emailed\":true}";
    private HttpServer identity;

    @BeforeEach
    void start() throws Exception {
        identity = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        identity.createContext("/", exchange -> {
            received.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            secret.set(exchange.getRequestHeaders().getFirst("X-Internal-Token"));
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
            if (bytes.length > 0) {
                exchange.getResponseBody().write(bytes);
            }
            exchange.close();
        });
        identity.start();
        Jwt jwt = Jwt.withTokenValue("jeton")
                .header("alg", "RS256")
                .subject(UUID.randomUUID().toString())
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(60))
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }

    @AfterEach
    void stop() {
        identity.stop(0);
        SecurityContextHolder.clearContext();
    }

    @Test
    void aPlanWithATeamForwardsItsCapAndTheShopName() {
        givenPlan(Set.of(PlanLimits.TEAM));
        givenShop(ShopStatus.PUBLISHED);

        var response = invite();

        assertThat(response.getStatusCode().value()).isEqualTo(201);
        assertThat(response.getBody().link()).isEqualTo("l");
        assertThat(received.get()).contains("\"shopName\":\"Chez Awa\"").contains("\"maxStaff\":3");
        assertThat(secret.get()).isEqualTo("secret");
    }

    @Test
    void withoutATeamInThePlanNothingIsSent() {
        givenPlan(Set.of());
        givenShop(ShopStatus.PUBLISHED);

        assertThatThrownBy(this::invite).isInstanceOf(TeamNotInPlanException.class);

        when(plans.forShop(shopId)).thenReturn(Optional.empty());
        assertThatThrownBy(this::invite).isInstanceOf(TeamNotInPlanException.class);
        assertThat(received.get()).isNull();
    }

    @Test
    void aClosedShopInvitesNobody() {
        givenPlan(Set.of(PlanLimits.TEAM));
        givenShop(ShopStatus.CLOSED);

        assertThatThrownBy(this::invite).isInstanceOf(ShopRejectedException.class);
        assertThat(received.get()).isNull();
    }

    @Test
    void refusalsOfIdentityAreGivenBack() {
        givenPlan(Set.of(PlanLimits.TEAM));
        givenShop(ShopStatus.PUBLISHED);
        status = 429;
        body = "{\"status\":429,\"code\":\"team.too-many\",\"title\":\"Trop\",\"retryAfterSeconds\":120}";

        assertThatThrownBy(this::invite).isInstanceOfSatisfying(TeamInvitationException.class, e -> {
            assertThat(e.status()).isEqualTo(429);
            assertThat(e.code()).isEqualTo("team.too-many");
            assertThat(e.retryAfterSeconds()).contains(120L);
        });
    }

    @Test
    void anyOtherFailureIsReportedAsUnavailable() {
        givenPlan(Set.of(PlanLimits.TEAM));
        givenShop(ShopStatus.PUBLISHED);
        for (int failure : new int[] {403, 500}) {
            status = failure;
            body = "";

            assertThatThrownBy(this::invite)
                    .isInstanceOfSatisfying(
                            TeamInvitationException.class,
                            e -> assertThat(e.code()).isEqualTo("team.unavailable"));
        }
        identity.stop(0);
        assertThatThrownBy(this::invite).isInstanceOf(TeamInvitationException.class);
    }

    private void givenPlan(Set<String> features) {
        when(plans.forShop(shopId)).thenReturn(Optional.of(new PlanLimits.Limits("PRO", 500, 3, false, features)));
    }

    private void givenShop(ShopStatus status) {
        ShopResponse shop = mock(ShopResponse.class);
        when(shop.name()).thenReturn("Chez Awa");
        when(shop.status()).thenReturn(status);
        when(reads.get(shopId)).thenReturn(shop);
    }

    private org.springframework.http.ResponseEntity<TeamInvitationController.Response> invite() {
        String url = "http://127.0.0.1:" + identity.getAddress().getPort();
        // Délais larges : à froid, sur une machine chargée, le premier appel dépasse ceux de la production.
        var patience = Duration.ofMinutes(1);
        var client = new IdentityTeam(
                RestClient.builder(),
                new ShopProperties(url, "secret", "butiki.ci"),
                new ObjectMapper(),
                patience,
                patience);
        var controller = new TeamInvitationController(reads, plans, client);
        var result = new AtomicReference<org.springframework.http.ResponseEntity<TeamInvitationController.Response>>();
        ShopContext.run(
                shopId,
                () -> result.set(controller.invite(
                        shopId, new TeamInvitationController.Request("awa@example.com", null, "Awa", "SELLER"))));
        return result.get();
    }
}
