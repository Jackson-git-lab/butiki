package ci.butiki.identity;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Ce que les services écrivent dans leurs journaux et exposent à Prometheus. */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        // Le contrôleur de test est ouvert, comme le sont les vrais endpoints de connexion.
        properties = "butiki.security.public-paths=/test/**")
@Import({TestcontainersConfiguration.class, ObservabilityTest.LoggingController.class})
@ExtendWith(OutputCaptureExtension.class)
class ObservabilityTest {

    private final HttpClient http = HttpClient.newHttpClient();

    @Value("${local.server.port}")
    int port;

    private HttpResponse<String> get(String path, String... headers) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
        if (headers.length > 0) {
            request.headers(headers);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void writesMaskedJsonLogsWithCorrelationAndTraceIds(CapturedOutput output) throws Exception {
        get("/test/sms", "X-Correlation-Id", "test-1234abcd");

        String line = output.getOut()
                .lines()
                .filter(l -> l.contains("Code envoyé au"))
                .findFirst()
                .orElseThrow();
        assertThat(line)
                .startsWith("{")
                .contains("\"message\":\"Code envoyé au ***78\"")
                .contains("\"X-Correlation-Id\":\"test-1234abcd\"")
                .containsPattern("\"traceId\":\"[0-9a-f]{32}\"")
                .doesNotContain("12 34 56 78");
    }

    @Test
    void exposesMetricsForPrometheus() throws Exception {
        var response = get("/actuator/prometheus");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("jvm_memory_used_bytes").contains("application=\"identity\"");
    }

    @TestConfiguration
    @RestController
    static class LoggingController {

        private static final Logger log = LoggerFactory.getLogger(LoggingController.class);

        @GetMapping("/test/sms")
        String sms() {
            log.info("Code envoyé au 07 12 34 56 78");
            return "ok";
        }
    }
}
