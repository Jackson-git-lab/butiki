package ci.butiki.notifications.template;

import ci.butiki.notifications.NotificationsProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class TemplateConfiguration {

    @Bean
    TemplateCatalog templateCatalog(NotificationsProperties properties) {
        var links = new TrackingLinks(
                properties.links().tracking(), properties.links().codeKey());
        return new TrackingLinkCatalog(new PropertiesTemplateCatalog(), links);
    }
}
