package ci.butiki.identity.sms;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class SmsConfiguration {

    @Bean
    @ConditionalOnProperty(name = "butiki.sms.provider", havingValue = "journal")
    SmsSender loggingSmsSender() {
        return new LoggingSmsSender();
    }

    @Bean
    @ConditionalOnProperty(name = "butiki.sms.provider", havingValue = "none")
    SmsSender disabledSmsSender() {
        return new DisabledSmsSender();
    }
}
