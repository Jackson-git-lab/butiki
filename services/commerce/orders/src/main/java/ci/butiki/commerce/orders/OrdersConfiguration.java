package ci.butiki.commerce.orders;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({
    DashboardProperties.class,
    OnlinePaymentProperties.class,
    RiskProperties.class,
    StatsProperties.class
})
class OrdersConfiguration {

    static final String DEV_KEY = "dev-seulement-a-remplacer";
    static final int MIN_KEY_LENGTH = 16;

    /** Avec le profil {@code prod}, le service ne démarre pas sans clé d'au moins 16 caractères, ni avec celle d'exemple. */
    @Bean
    ClientIpFingerprint clientIpFingerprint(RiskProperties properties, Environment environment) {
        String key = properties.ipKey() == null ? "" : properties.ipKey().strip();
        boolean production = environment.acceptsProfiles(Profiles.of("prod"));
        if (production && (key.length() < MIN_KEY_LENGTH || key.equals(DEV_KEY))) {
            throw new IllegalStateException("butiki.risk.ip-key manquante, trop courte ou d'exemple (RISK_IP_KEY)");
        }
        return new ClientIpFingerprint(key);
    }
}
