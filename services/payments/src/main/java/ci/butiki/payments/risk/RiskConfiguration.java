package ci.butiki.payments.risk;

import ci.butiki.payments.secrets.NumberFingerprint;
import ci.butiki.payments.secrets.SecretCipher;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Clock;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

/**
 * Moteur de risque. {@code butiki.risk.enabled=false} le coupe entièrement ; {@code butiki.risk.shadow=true} (par
 * défaut) calcule tout, sans alerte ni retenue.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(RiskProperties.class)
@ConditionalOnBooleanProperty(name = "butiki.risk.enabled", matchIfMissing = true)
class RiskConfiguration {

    @Bean
    RiskStore riskStore(JdbcTemplate jdbc, JsonMapper json) {
        return new RiskStore(jdbc, json);
    }

    @Bean
    RiskHashes riskHashes(NumberFingerprint fingerprint) {
        return new RiskHashes(fingerprint);
    }

    @Bean
    RiskMetrics riskMetrics(MeterRegistry registry) {
        return new RiskMetrics(registry);
    }

    @Bean
    RiskRules riskRules(RiskStore store, RiskProperties properties) {
        return new RiskRules(store, properties);
    }

    @Bean
    RiskEngine riskEngine(
            RiskStore store,
            RiskRules rules,
            RiskProperties properties,
            RiskHashes hashes,
            SecretCipher cipher,
            RiskMetrics metrics,
            Clock clock) {
        return new RiskEngine(store, rules, properties, hashes, cipher, metrics, clock);
    }

    @Bean
    RiskJob riskJob(
            RiskStore store,
            RiskEngine engine,
            RiskProperties properties,
            RiskMetrics metrics,
            TransactionTemplate transactions,
            ObjectProvider<AmqpAdmin> admin,
            Clock clock) {
        return new RiskJob(store, engine, properties, metrics, transactions, admin, clock);
    }

    @Bean
    RiskCases riskCases(
            JdbcTemplate jdbc,
            TransactionTemplate transactions,
            JsonMapper json,
            RiskProperties properties,
            Clock clock) {
        return new RiskCases(jdbc, transactions, json, properties, clock);
    }

    @Bean
    RiskController riskController(RiskCases cases, NumberFingerprint fingerprint) {
        return new RiskController(cases, fingerprint);
    }

    @Bean
    RiskErrors riskErrors() {
        return new RiskErrors();
    }
}
