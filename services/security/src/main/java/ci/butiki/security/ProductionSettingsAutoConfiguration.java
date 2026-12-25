package ci.butiki.security;

import java.util.List;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;

/**
 * Avec le profil {@code prod}, refuse de démarrer sur des réglages de développement. La vérification a lieu avant la
 * création du premier composant : rien ne se connecte à la base ni ne sert de requête.
 */
@AutoConfiguration
@Profile("prod")
public class ProductionSettingsAutoConfiguration {

    @Bean
    static BeanFactoryPostProcessor productionSettingsCheck(Environment environment) {
        return factory -> {
            List<String> problems = Binder.get(environment)
                    .bindOrCreate("butiki.production", ProductionSettings.class)
                    .problems();
            if (!problems.isEmpty()) {
                throw new IllegalStateException(
                        "Démarrage en production refusé, réglages à corriger :\n- " + String.join("\n- ", problems));
            }
        };
    }
}
