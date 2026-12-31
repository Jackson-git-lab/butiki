package ci.butiki.identity.otp;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import org.junit.jupiter.api.Test;

class PhoneChangeNoticesTest {

    private final ArrayList<String> sent = new ArrayList<>();

    @Test
    void warnsThePreviousNumberAndTheEmail() {
        var notices = new PhoneChangeNotices(
                (phone, text) -> sent.add(phone), (to, subject, text) -> sent.add(to + " " + text));

        notices.send("+2250505050505", "awa@example.com", "+2250712345678", "fr");

        assertThat(sent).hasSize(2).first().isEqualTo("+2250505050505");
        assertThat(sent.getLast())
                .startsWith("awa@example.com")
                .contains("se termine par 78")
                .doesNotContain("0712345678");
    }

    @Test
    void aFailedSmsDoesNotStopTheEmail() {
        var notices = new PhoneChangeNotices(
                (phone, text) -> {
                    throw new IllegalStateException("fournisseur arrêté");
                },
                (to, subject, text) -> sent.add(to));

        notices.send("+2250505050505", "awa@example.com", "+2250712345678", "en");

        assertThat(sent).containsExactly("awa@example.com");
    }

    @Test
    void textMessagesFitInOneSms() {
        assertThat(PhoneChangeNotices.shortText(true)).hasSizeLessThanOrEqualTo(160);
        assertThat(PhoneChangeNotices.shortText(false)).hasSizeLessThanOrEqualTo(160);
    }
}
