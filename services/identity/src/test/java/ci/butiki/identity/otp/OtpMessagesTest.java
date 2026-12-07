package ci.butiki.identity.otp;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.Locale;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class OtpMessagesTest {

    /** Alphabet GSM 03.38 de base (sans la table d'extension) : un caractère hors de cette liste passe le SMS en UCS-2. */
    private static final String GSM_7 = "@£$¥èéùìòÇ\nØø\rÅåΔ_ΦΓΛΩΠΨΣΘΞÆæßÉ !\"#¤%&'()*+,-./0123456789:;<=>?"
            + "¡ABCDEFGHIJKLMNOPQRSTUVWXYZÄÖÑÜ§¿abcdefghijklmnopqrstuvwxyzäöñüà";

    @ParameterizedTest
    @ValueSource(strings = {"fr", "en"})
    void fitsInOneGsmSms(String language) {
        String text = OtpMessages.sms("004217", Duration.ofMinutes(5), Locale.of(language));

        assertThat(text).contains("004217").contains("5 min").hasSizeLessThanOrEqualTo(160);
        assertThat(text.chars()).allMatch(c -> GSM_7.indexOf(c) >= 0);
    }

    @ParameterizedTest
    @ValueSource(strings = {"fr", "en"})
    void emailCarriesTheCodeInTheSubject(String language) {
        var mail = OtpMessages.email("004217", Duration.ofMinutes(5), Locale.of(language));

        assertThat(mail.subject()).startsWith("004217").doesNotContain("\n");
        assertThat(mail.text()).contains("004217").contains("5 min");
    }
}
