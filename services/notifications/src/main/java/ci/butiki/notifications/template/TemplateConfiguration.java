package ci.butiki.notifications.template;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class TemplateConfiguration {

    @Bean
    TemplateCatalog templateCatalog() {
        return new PropertiesTemplateCatalog();
    }
}
