package ci.butiki.payments.payment;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PaymentTokensTest {

    private static final UUID ORDER = UUID.fromString("01938a6e-7c19-7000-8000-00000000abcd");
    private static final String TOKEN = "AZOKbnwZcACAAAAAAACrzQ.nYzvEn2_AvQysXFksEC52w";

    private final PaymentTokens tokens = new PaymentTokens(new PaymentProperties(Map.of(), "cle", null));

    /** Exemple partagé avec Commerce, qui émet le jeton. */
    @Test
    void sameTokenAsCommerce() {
        assertThat(tokens.issue(ORDER)).isEqualTo(TOKEN);
        assertThat(tokens.orderId(TOKEN)).contains(ORDER);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "",
                "abc",
                "AZOKbnwZcACAAAAAAACrzQ.nYzvEn2_AvQysXFksEC52A",
                "AZOKbnwZcACAAAAAAACrzQ.AAAAAAAAAAAAAAAAAAAAAA",
                "AZOKbnwZcACAAAAAAACr!!.nYzvEn2_AvQysXFksEC52w",
                "AZOKbnwZcACAAAAAAACrzQAnYzvEn2_AvQysXFksEC52w",
                "AZOKbnwZ.cACAAAAAAACrzQnYzvEn2_AvQysXFksEC52w"
            })
    void anyOtherTextIsRefused(String token) {
        assertThat(tokens.orderId(token)).isEmpty();
    }
}
