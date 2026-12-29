package ci.butiki.commerce.media;

import java.net.URI;
import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * @param endpoint API S3 de Garage, telle que Commerce la joint
 * @param publicEndpoint API S3 telle que le navigateur la joint : hôte des URL d'envoi signées
 * @param publicBaseUrl adresse publique des fichiers (CDN en production)
 * @param maxBytes taille maximale d'une image envoyée
 * @param maxPixels nombre maximal de pixels : une petite image compressée peut en annoncer des milliards
 * @param uploadUrlTtl durée de validité de l'URL d'envoi
 * @param widths largeurs générées, en pixels
 * @param quality qualité WebP, de 0 à 1
 */
@ConfigurationProperties("butiki.media")
public record MediaProperties(
        URI endpoint,
        URI publicEndpoint,
        @DefaultValue("garage") String region,
        @DefaultValue("butiki-media") String bucket,
        String accessKey,
        String secretKey,
        URI publicBaseUrl,
        @DefaultValue("10485760") long maxBytes,
        @DefaultValue("40000000") long maxPixels,
        @DefaultValue("10m") Duration uploadUrlTtl,
        @DefaultValue({"320", "640", "1080", "1600"}) List<Integer> widths,
        @DefaultValue("0.8") float quality) {}
