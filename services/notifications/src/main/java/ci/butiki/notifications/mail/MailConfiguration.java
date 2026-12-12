package ci.butiki.notifications.mail;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.javamail.JavaMailSender;

@Configuration(proxyBeanMethods = false)
class MailConfiguration {

    @Bean
    @ConditionalOnProperty(name = "butiki.mail.provider", havingValue = "smtp")
    MailSender smtpMailSender(JavaMailSender smtp, @Value("${butiki.mail.from}") String from) {
        return new SmtpMailSender(smtp, from);
    }

    @Bean
    @ConditionalOnProperty(name = "butiki.mail.provider", havingValue = "journal", matchIfMissing = true)
    MailSender loggingMailSender() {
        return new LoggingMailSender();
    }
}
