package ci.butiki.identity.google;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class GoogleSignInTest {

    @Test
    void unavailableWithoutClientId() {
        var properties = new GoogleProperties("", "", "", "", "", "", "", Duration.ofMinutes(10));
        var google = new GoogleSignIn(properties, null, null, null, null, null, null);

        assertThatExceptionOfType(GoogleRejectedException.class)
                .isThrownBy(() -> google.start("/commandes"))
                .satisfies(e -> {
                    assertThat(e.reason()).isEqualTo(GoogleRejectedException.Reason.UNAVAILABLE);
                    assertThat(e.returnPath()).isEqualTo("/commandes");
                });
    }

    /** Ni dépôt d'états ni appel à Google : le refus arrive avant, l'état n'est pas consommé. */
    @Test
    void refusesAReturnFromAnotherBrowser() {
        var properties = new GoogleProperties("", "", "", "", "", "", "", Duration.ofMinutes(10));
        var google = new GoogleSignIn(properties, null, null, null, null, null, null);

        for (String fingerprint : new String[] {null, "", GoogleSignIn.s256("autre-state")}) {
            assertThatExceptionOfType(GoogleRejectedException.class)
                    .isThrownBy(() -> google.complete("code", "state", null, fingerprint))
                    .satisfies(e -> assertThat(e.reason()).isEqualTo(GoogleRejectedException.Reason.INVALID_STATE));
        }
    }

    @Test
    void callbackPathIsTheOneSeenByTheBrowser() {
        var properties = new GoogleProperties(
                "", "", "https://pro.butiki.ci/api/auth/google/callback", "", "", "", "", Duration.ofMinutes(10));

        assertThat(properties.callbackPath()).isEqualTo("/api/auth/google/callback");
    }

    /** Valeur attendue calculée à part : base64url(sha256(vérificateur)), sans « = ». */
    @Test
    void s256IsBase64UrlOfSha256() {
        assertThat(GoogleSignIn.s256("dBjftJeZ4CVP-mB0unHmXzrqN0Ue-pEhy6hmNhRo5ac"))
                .isEqualTo("iK1fi-ua39iBREOZ4Ru5UcFmaMpmT9jHccEQIIqCodo");
    }
}
