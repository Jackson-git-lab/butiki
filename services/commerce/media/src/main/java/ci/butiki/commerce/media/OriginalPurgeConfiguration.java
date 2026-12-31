package ci.butiki.commerce.media;

import java.time.Clock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Purge des photos d'origine ; {@code butiki.media.original-purge.enabled=false} la coupe. */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnBooleanProperty(name = "butiki.media.original-purge.enabled", matchIfMissing = true)
class OriginalPurgeConfiguration {

    @Bean
    OriginalPurge originalPurge(MediaStorage storage, Clock clock) {
        return new OriginalPurge(storage, clock);
    }
}
