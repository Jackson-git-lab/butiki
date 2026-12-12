package ci.butiki.payments.jeko;

import io.micrometer.core.instrument.MeterRegistry;
import java.net.http.HttpClient;
import java.time.Clock;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(JekoProperties.class)
class JekoConfiguration {

    /** Un seul objet pour les deux ports : limiteur de débit et blocage sont communs. */
    @Bean
    HttpJeko jeko(JekoProperties properties, Clock clock, MeterRegistry meters) {
        JekoAddresses addresses =
                new JekoAddresses(properties.baseUrl(), properties.simulator(), properties.redirectHosts());
        HttpClient http = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                // Les clés ne suivent jamais une redirection.
                .followRedirects(HttpClient.Redirect.NEVER)
                .connectTimeout(properties.connectTimeout())
                .build();
        JdkClientHttpRequestFactory requests = new JdkClientHttpRequestFactory(http);
        requests.setReadTimeout(properties.readTimeout());
        RestClient client = RestClient.builder()
                .baseUrl(properties.baseUrl().toString())
                .requestFactory(requests)
                .build();
        return new HttpJeko(client, new JekoCalls(properties, clock, meters), addresses, properties);
    }

    @Bean
    JekoWebhooks jekoWebhooks() {
        return new HmacJekoWebhooks();
    }
}
