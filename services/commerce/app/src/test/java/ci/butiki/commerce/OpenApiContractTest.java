package ci.butiki.commerce;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Le contrat committé (contracts/openapi/commerce.json) doit être celui que les annotations produisent : le client
 * TypeScript en est généré. Une différence veut dire qu'il a été modifié à la main ou qu'une annotation a changé :
 * relancer tools/openapi/export.sh et committer le résultat.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class OpenApiContractTest {

    private static final Path CONTRACT = Path.of("../../../contracts/openapi/commerce.json");

    @Value("${local.server.port}")
    int port;

    @Test
    void committedContractMatchesTheService() throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/v3/api-docs"))
                .build();
        var response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).isEqualTo(200);

        JsonMapper json = JsonMapper.builder().build();
        JsonNode served = json.readTree(response.body());
        // L'adresse de la machine qui exporte n'est pas dans le contrat.
        ((ObjectNode) served).remove("servers");
        JsonNode committed = json.readTree(Files.readString(CONTRACT));

        assertThat(served)
                .as("contracts/openapi/commerce.json est périmé : lancer tools/openapi/export.sh")
                .isEqualTo(committed);
    }
}
