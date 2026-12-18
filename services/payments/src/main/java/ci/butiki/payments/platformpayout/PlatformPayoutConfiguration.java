package ci.butiki.payments.platformpayout;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(PlatformPayoutProperties.class)
class PlatformPayoutConfiguration {}
