package ci.butiki.commerce.media;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import software.amazon.awssdk.auth.credentials.AnonymousCredentialsProvider;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.checksums.RequestChecksumCalculation;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.S3Object;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

/** Garage, compatible S3. Adresses « path-style » ({@code endpoint/bucket/clé}) : Garage n'a pas de DNS par bucket. */
class S3MediaStorage implements MediaStorage {

    private final S3Client client;
    private final S3Presigner presigner;
    private final String bucket;

    S3MediaStorage(MediaProperties properties) {
        // Sans clé (tests, première installation), le client se crée quand même ; Garage refusera les appels.
        AwsCredentialsProvider credentials =
                properties.accessKey() == null || properties.accessKey().isBlank()
                        ? AnonymousCredentialsProvider.create()
                        : StaticCredentialsProvider.create(
                                AwsBasicCredentials.create(properties.accessKey(), properties.secretKey()));
        var pathStyle = S3Configuration.builder().pathStyleAccessEnabled(true).build();
        Region region = Region.of(properties.region());
        this.client = S3Client.builder()
                .endpointOverride(properties.endpoint())
                .region(region)
                .credentialsProvider(credentials)
                .serviceConfiguration(pathStyle)
                // Garage refuse la signature des envois avec somme de contrôle en fin de corps, le défaut du SDK.
                .requestChecksumCalculation(RequestChecksumCalculation.WHEN_REQUIRED)
                .build();
        this.presigner = S3Presigner.builder()
                // L'hôte fait partie de la signature : il doit être celui que le navigateur appelle.
                .endpointOverride(properties.publicEndpoint())
                .region(region)
                .credentialsProvider(credentials)
                .serviceConfiguration(pathStyle)
                .build();
        this.bucket = properties.bucket();
    }

    @Override
    public URI presignUpload(String key, String contentType, long contentLength, Duration ttl) {
        var request = presigner.presignPutObject(p -> p.signatureDuration(ttl)
                .putObjectRequest(
                        o -> o.bucket(bucket).key(key).contentType(contentType).contentLength(contentLength)));
        return URI.create(request.url().toString());
    }

    @Override
    public Optional<Long> size(String key) {
        try {
            return Optional.of(client.headObject(h -> h.bucket(bucket).key(key)).contentLength());
        } catch (NoSuchKeyException e) {
            return Optional.empty();
        } catch (software.amazon.awssdk.services.s3.model.S3Exception e) {
            if (e.statusCode() == 404) {
                return Optional.empty();
            }
            throw e;
        }
    }

    @Override
    public byte[] read(String key) {
        return client.getObjectAsBytes(g -> g.bucket(bucket).key(key)).asByteArray();
    }

    @Override
    public void write(String key, byte[] content, String contentType, String cacheControl) {
        client.putObject(
                p -> p.bucket(bucket).key(key).contentType(contentType).cacheControl(cacheControl),
                RequestBody.fromBytes(content));
    }

    @Override
    public void delete(String key) {
        client.deleteObject(d -> d.bucket(bucket).key(key));
    }

    @Override
    public List<String> keys(String prefix) {
        return client.listObjectsV2Paginator(l -> l.bucket(bucket).prefix(prefix)).contents().stream()
                .map(S3Object::key)
                .toList();
    }

    @Override
    public List<String> keysOlderThan(String prefix, Instant before) {
        return client.listObjectsV2Paginator(l -> l.bucket(bucket).prefix(prefix)).contents().stream()
                .filter(object -> object.lastModified().isBefore(before))
                .map(S3Object::key)
                .toList();
    }
}
