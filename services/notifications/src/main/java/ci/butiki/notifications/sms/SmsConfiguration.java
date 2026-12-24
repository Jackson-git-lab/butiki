package ci.butiki.notifications.sms;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.ratelimiter.RateLimiter;
import io.github.resilience4j.ratelimiter.RateLimiterConfig;
import java.net.http.HttpClient;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(SmsProperties.class)
class SmsConfiguration {

    @Bean
    SmsSender loggingSmsSender() {
        return new LoggingSmsSender();
    }

    /** Créé seulement si {@code butiki.sms.orange-ci.enabled=true} : sans clé Orange, rien n'est envoyé à Orange. */
    @Bean
    @ConditionalOnBooleanProperty("butiki.sms.orange-ci.enabled")
    SmsSender orangeCiSmsSender(SmsProperties properties, Clock clock) {
        SmsProperties.OrangeCi orange = properties.orangeCi();
        if (orange.clientId().isBlank()
                || orange.clientSecret().isBlank()
                || orange.senderAddress().isBlank()) {
            throw new IllegalStateException(
                    "butiki.sms.orange-ci : client-id, client-secret et sender-address sont obligatoires quand l'adaptateur est activé");
        }
        HttpClient http =
                HttpClient.newBuilder().connectTimeout(orange.connectTimeout()).build();
        JdkClientHttpRequestFactory requests = new JdkClientHttpRequestFactory(http);
        requests.setReadTimeout(orange.readTimeout());
        RestClient client = RestClient.builder()
                .baseUrl(orange.baseUrl())
                .requestFactory(requests)
                .build();
        CircuitBreaker breaker = CircuitBreaker.of(
                OrangeCiSmsSender.PROVIDER,
                CircuitBreakerConfig.custom()
                        .slidingWindowSize(10)
                        .minimumNumberOfCalls(5)
                        .failureRateThreshold(50)
                        .waitDurationInOpenState(Duration.ofSeconds(30))
                        .build());
        RateLimiter limiter = RateLimiter.of(
                OrangeCiSmsSender.PROVIDER,
                RateLimiterConfig.custom()
                        .limitForPeriod(orange.ratePerSecond())
                        .limitRefreshPeriod(Duration.ofSeconds(1))
                        .timeoutDuration(Duration.ofSeconds(1))
                        .build());
        return new OrangeCiSmsSender(
                client,
                new OrangeTokenClient(client, orange.clientId(), orange.clientSecret(), clock),
                orange.senderAddress(),
                breaker,
                limiter);
    }

    @Bean
    SmsRouter smsRouter(List<SmsSender> senders, SmsProperties properties, Environment environment) {
        // Le fournisseur par défaut est vérifié avec les autres réglages de production ; les routes, ici.
        if (environment.acceptsProfiles(Profiles.of("prod"))
                && properties.routes().containsValue(LoggingSmsSender.PROVIDER)) {
            throw new IllegalStateException("butiki.sms.routes : « journal » est réservé au développement");
        }
        return new SmsRouter(senders, properties.routes(), properties.defaultProvider(), properties.senderName());
    }
}
