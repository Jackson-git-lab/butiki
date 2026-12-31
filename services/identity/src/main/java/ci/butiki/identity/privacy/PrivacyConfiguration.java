package ci.butiki.identity.privacy;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({PrivacyProperties.class, DeletionProperties.class})
class PrivacyConfiguration {}
