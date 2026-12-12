package ci.butiki.payments.jeko;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class HmacJekoWebhooksTest {

    // Vecteur de référence de HMAC-SHA256.
    private static final byte[] BODY = "The quick brown fox jumps over the lazy dog".getBytes(StandardCharsets.UTF_8);
    private static final String SIGNATURE = "f7bc83f430538424b13298e6aa6fb143ef4d59a14946175997479dbc2d1a3cd8";

    private final JekoWebhooks webhooks = new HmacJekoWebhooks();

    @Test
    void acceptsTheSignatureOfTheRawBody() {
        assertThat(webhooks.verify(BODY, SIGNATURE, "key")).isTrue();
    }

    @Test
    void refusesAnythingElse() {
        assertThat(webhooks.verify("autre corps".getBytes(StandardCharsets.UTF_8), SIGNATURE, "key"))
                .isFalse();
        assertThat(webhooks.verify(BODY, SIGNATURE.replace('f', 'e'), "key")).isFalse();
        assertThat(webhooks.verify(BODY, SIGNATURE.substring(2), "key")).isFalse();
        assertThat(webhooks.verify(BODY, "pas-hexadécimal", "key")).isFalse();
        assertThat(webhooks.verify(BODY, null, "key")).isFalse();
        assertThat(webhooks.verify(null, SIGNATURE, "key")).isFalse();
    }

    @Test
    void eachMerchantHasItsOwnSecretAndWithoutOneEveryCallIsRefused() {
        assertThat(webhooks.verify(BODY, SIGNATURE, "secret-d-un-autre")).isFalse();
        assertThat(webhooks.verify(BODY, SIGNATURE, "")).isFalse();
        assertThat(webhooks.verify(BODY, SIGNATURE, null)).isFalse();
    }
}
