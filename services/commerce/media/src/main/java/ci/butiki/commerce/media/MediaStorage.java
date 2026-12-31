package ci.butiki.commerce.media;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** Stockage des fichiers : Garage (S3) en vrai, en mémoire dans les tests. */
public interface MediaStorage {

    /** URL d'envoi direct par le navigateur, signée pour ce type et cette taille exacts. */
    URI presignUpload(String key, String contentType, long contentLength, Duration ttl);

    /** Taille du fichier, s'il existe. */
    Optional<Long> size(String key);

    byte[] read(String key);

    void write(String key, byte[] content, String contentType, String cacheControl);

    void delete(String key);

    /** Toutes les clés commençant par {@code prefix}. */
    List<String> keys(String prefix);

    /** Clés commençant par {@code prefix}, écrites avant {@code before}. */
    default List<String> keysOlderThan(String prefix, Instant before) {
        return List.of();
    }
}
