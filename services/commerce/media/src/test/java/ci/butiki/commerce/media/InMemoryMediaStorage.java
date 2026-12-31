package ci.butiki.commerce.media;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/** Stockage en mémoire pour les tests ; garde aussi l'en-tête Cache-Control de chaque fichier. */
class InMemoryMediaStorage implements MediaStorage {

    final Map<String, byte[]> files = new ConcurrentHashMap<>();
    final Map<String, String> cacheControl = new ConcurrentHashMap<>();
    /** Date d'écriture des fichiers ; sans entrée, le fichier est récent. */
    final Map<String, Instant> writtenAt = new ConcurrentHashMap<>();

    @Override
    public URI presignUpload(String key, String contentType, long contentLength, Duration ttl) {
        return URI.create("https://s3.test/butiki-media/" + key + "?X-Amz-Signature=test");
    }

    @Override
    public Optional<Long> size(String key) {
        return Optional.ofNullable(files.get(key)).map(b -> (long) b.length);
    }

    @Override
    public byte[] read(String key) {
        return files.get(key);
    }

    @Override
    public void write(String key, byte[] content, String contentType, String cacheControl) {
        files.put(key, content);
        if (cacheControl != null) {
            this.cacheControl.put(key, cacheControl);
        }
    }

    @Override
    public void delete(String key) {
        files.remove(key);
    }

    @Override
    public List<String> keys(String prefix) {
        return files.keySet().stream().filter(key -> key.startsWith(prefix)).toList();
    }

    @Override
    public List<String> keysOlderThan(String prefix, Instant before) {
        return files.keySet().stream()
                .filter(key -> key.startsWith(prefix))
                .filter(key -> writtenAt.getOrDefault(key, Instant.MAX).isBefore(before))
                .toList();
    }
}
