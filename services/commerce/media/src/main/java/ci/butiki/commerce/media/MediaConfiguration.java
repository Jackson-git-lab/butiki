package ci.butiki.commerce.media;

import java.util.concurrent.Executors;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(MediaProperties.class)
class MediaConfiguration {

    @Bean
    MediaStorage mediaStorage(MediaProperties properties) {
        return new S3MediaStorage(properties);
    }

    @Bean
    ImageResizer imageResizer(MediaProperties properties) {
        return new ImageResizer(properties.maxPixels(), properties.quality());
    }

    /**
     * Deux images traitées à la fois au plus : le redimensionnement consomme beaucoup de mémoire et de processeur,
     * l'API doit rester réactive.
     */
    @Bean
    MediaProcessor mediaProcessor(
            MediaRepository media,
            MediaStorage storage,
            ImageResizer resizer,
            MediaProperties properties,
            PlatformTransactionManager transactionManager) {
        return new MediaProcessor(
                media,
                storage,
                resizer,
                properties,
                new TransactionTemplate(transactionManager),
                Executors.newFixedThreadPool(
                        2, Thread.ofPlatform().name("media-", 0).daemon().factory()));
    }
}
