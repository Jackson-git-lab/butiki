package ci.butiki.payments.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import ci.butiki.payments.TestTokens;
import ci.butiki.payments.TestcontainersConfiguration;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Part de Paiements dans l'export : les comptes des boutiques possédées, sans numéro en clair ni clé. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, TestTokens.class})
class MyPaymentsExportTest {

    @LocalServerPort
    int port;

    @Autowired
    TestTokens.Issuer tokens;

    @Autowired
    JdbcTemplate jdbc;

    @MockitoBean
    SubjectLookup subjects;

    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = JsonMapper.builder().build();

    private UUID merchantAccount(String businessName) {
        UUID shopId = UUID.randomUUID();
        jdbc.update(
                "insert into payments.merchant_accounts (shop_id, country, business_name, status, secret_key_version,"
                        + " payout_number_enc, payout_number_hash, payout_number_masked)"
                        + " values (?, 'CI', ?, 'DRAFT', 1, ?, 'empreinte', '+225********04')",
                shopId,
                businessName,
                new byte[] {1, 2, 3});
        jdbc.update(
                "insert into payments.merchant_account_changes (shop_id, position, kind, from_value, to_value,"
                        + " actor_account_id) values (?, 1, 'STATUS', null, 'DRAFT', ?)",
                shopId,
                UUID.randomUUID());
        return shopId;
    }

    private HttpResponse<String> export(String token) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/payments/mine/export"));
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void exportsTheAccountsOfTheOwnedShopsOnly() throws Exception {
        UUID mine = merchantAccount("Chez Awa");
        merchantAccount("Chez Moussa");
        UUID account = UUID.randomUUID();
        when(subjects.current(anyString()))
                .thenReturn(new SubjectLookup.Subject(account, List.of(mine, UUID.randomUUID())));

        var response = export(tokens.customer(account));

        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        assertThat(response.headers().firstValue("Cache-Control")).hasValue("no-store");
        JsonNode accounts = json.readTree(response.body()).get("accounts");
        assertThat(accounts).hasSize(1);
        assertThat(accounts.get(0).get("shopId").asString()).isEqualTo(mine.toString());
        assertThat(accounts.get(0).get("payoutNumberMasked").asString()).isEqualTo("+225********04");
        assertThat(accounts.get(0).get("history")).hasSize(1);
        assertThat(response.body()).doesNotContain("Chez Moussa", "empreinte", "actor");
    }

    @Test
    void anOldOrMissingAuthenticationAndARefusalOfIdentityStopTheExport() throws Exception {
        UUID account = UUID.randomUUID();
        var old = export(
                tokens.ownerSignedInAt(account, UUID.randomUUID(), Instant.now().minus(Duration.ofMinutes(11))));
        assertThat(old.statusCode()).isEqualTo(403);
        assertThat(old.body()).contains("auth.reauthentication-required");
        assertThat(export(null).statusCode()).isEqualTo(401);

        when(subjects.current(anyString())).thenThrow(new SubjectLookup.RefusedException(403, "mfa.required", null));
        var refused = export(tokens.customer(account));
        assertThat(refused.statusCode()).isEqualTo(403);
        assertThat(refused.body()).contains("mfa.required");
    }
}
