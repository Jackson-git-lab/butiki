package ci.butiki.commerce.orders;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({DashboardProperties.class, OnlinePaymentProperties.class})
class OrdersConfiguration {}
