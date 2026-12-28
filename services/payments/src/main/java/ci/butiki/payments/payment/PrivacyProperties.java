package ci.butiki.payments.payment;

import java.time.Period;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Durées de conservation des données personnelles ({@code butiki.privacy.*}).
 *
 * @param payerTraceRetention conservation de l'empreinte et du repère masqué du numéro du payeur
 */
@ConfigurationProperties("butiki.privacy")
record PrivacyProperties(@DefaultValue("3y") Period payerTraceRetention) {

    PrivacyProperties {
        if (payerTraceRetention.isNegative() || payerTraceRetention.isZero()) {
            throw new IllegalStateException("butiki.privacy.payer-trace-retention : durée positive attendue");
        }
    }
}
