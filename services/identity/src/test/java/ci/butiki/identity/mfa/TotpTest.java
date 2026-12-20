package ci.butiki.identity.mfa;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class TotpTest {

    /** Secret des annexes des RFC 4226 et 6238 : « 12345678901234567890 » en ASCII. */
    private static final byte[] RFC_SECRET = "12345678901234567890".getBytes(StandardCharsets.US_ASCII);

    @Test
    void matchesRfc4226AppendixD() {
        List<String> expected = List.of(
                "755224", "287082", "359152", "969429", "338314", "254676", "287922", "162583", "399871", "520489");
        for (int counter = 0; counter < expected.size(); counter++) {
            assertThat(Totp.code(RFC_SECRET, counter)).isEqualTo(expected.get(counter));
        }
    }

    /** Annexe B de la RFC 6238 (HMAC-SHA1) : les 8 chiffres du RFC, ramenés à leurs 6 derniers. */
    @Test
    void matchesRfc6238AppendixB() {
        assertThat(codeAt(59)).isEqualTo("287082");
        assertThat(codeAt(1_111_111_109L)).isEqualTo("081804");
        assertThat(codeAt(1_111_111_111L)).isEqualTo("050471");
        assertThat(codeAt(1_234_567_890L)).isEqualTo("005924");
        assertThat(codeAt(2_000_000_000L)).isEqualTo("279037");
        assertThat(codeAt(20_000_000_000L)).isEqualTo("353130");
    }

    private static String codeAt(long epochSecond) {
        return Totp.code(RFC_SECRET, Totp.stepAt(Instant.ofEpochSecond(epochSecond)));
    }

    @Test
    void acceptsOneStepEitherSide() {
        Instant now = Instant.ofEpochSecond(1_234_567_890L);
        long step = Totp.stepAt(now);

        assertThat(Totp.verify(RFC_SECRET, Totp.code(RFC_SECRET, step), now)).hasValue(step);
        assertThat(Totp.verify(RFC_SECRET, Totp.code(RFC_SECRET, step - 1), now))
                .hasValue(step - 1);
        assertThat(Totp.verify(RFC_SECRET, Totp.code(RFC_SECRET, step + 1), now))
                .hasValue(step + 1);
    }

    @Test
    void refusesTwoStepsAway() {
        Instant now = Instant.ofEpochSecond(1_234_567_890L);
        long step = Totp.stepAt(now);

        assertThat(Totp.verify(RFC_SECRET, Totp.code(RFC_SECRET, step - 2), now))
                .isEmpty();
        assertThat(Totp.verify(RFC_SECRET, Totp.code(RFC_SECRET, step + 2), now))
                .isEmpty();
    }

    @Test
    void refusesMalformedCodes() {
        Instant now = Instant.ofEpochSecond(59);
        assertThat(Totp.verify(RFC_SECRET, null, now)).isEmpty();
        assertThat(Totp.verify(RFC_SECRET, "", now)).isEmpty();
        assertThat(Totp.verify(RFC_SECRET, "28708", now)).isEmpty();
        assertThat(Totp.verify(RFC_SECRET, "2870822", now)).isEmpty();
        assertThat(Totp.verify(RFC_SECRET, "28708a", now)).isEmpty();
    }

    @Test
    void otpauthUriCarriesSecretAndIssuer() {
        String uri = Totp.otpauthUri("Butiki", "awa@example.ci", RFC_SECRET);

        assertThat(uri)
                .startsWith("otpauth://totp/Butiki:awa%40example.ci?secret=" + Base32.encode(RFC_SECRET))
                .contains("&issuer=Butiki")
                .contains("&digits=6")
                .contains("&period=30");
    }
}
