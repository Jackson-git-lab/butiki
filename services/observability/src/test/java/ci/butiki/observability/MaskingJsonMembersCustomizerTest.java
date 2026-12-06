package ci.butiki.observability;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.json.JsonWriter;

class MaskingJsonMembersCustomizerTest {

    @Test
    void masksEveryTextValueOfTheJsonLine() {
        JsonWriter<Map<String, String>> writer = JsonWriter.of(members -> {
            members.add("message", m -> m.get("message"));
            members.add("customer", m -> m.get("customer"));
            members.add("status", m -> m.get("status"));
            new MaskingJsonMembersCustomizer().customize((JsonWriter.Members) members);
        });

        String json = writer.writeToString(
                Map.of("message", "Code envoyé au 07 12 34 56 78", "customer", "awa@exemple.ci", "status", "OK"));

        assertThat(json)
                .contains("\"message\":\"Code envoyé au ***78\"")
                .contains("\"customer\":\"a***@exemple.ci\"")
                .contains("\"status\":\"OK\"");
    }
}
