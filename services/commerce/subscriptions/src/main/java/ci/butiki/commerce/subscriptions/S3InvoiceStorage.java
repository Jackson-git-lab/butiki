package ci.butiki.commerce.subscriptions;

import java.net.URI;
import java.time.Duration;
import software.amazon.awssdk.auth.credentials.AnonymousCredentialsProvider;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.client.config.ClientOverrideConfiguration;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

/** Garage, compatible S3, adresses « path-style ». Même montage que le stockage des images, autre compartiment. */
class S3InvoiceStorage implements InvoiceStorage {

    private static final String CONTENT_TYPE = "application/pdf";

    private final S3Client client;
    private final S3Presigner presigner;
    private final String bucket;

    S3InvoiceStorage(InvoiceProperties properties) {
        // Sans clé (tests, première installation), le client se crée quand même ; Garage refusera les appels.
        AwsCredentialsProvider credentials =
                properties.accessKey() == null || properties.accessKey().isBlank()
                        ? AnonymousCredentialsProvider.create()
                        : StaticCredentialsProvider.create(
                                AwsBasicCredentials.create(properties.accessKey(), properties.secretKey()));
        var pathStyle = S3Configuration.builder().pathStyleAccessEnabled(true).build();
        Region region = Region.of(properties.region());
        // Garage lent ou muet : le règlement et la tâche de rattrapage ne doivent pas rester bloqués.
        var timeouts = ClientOverrideConfiguration.builder()
                .apiCallTimeout(Duration.ofSeconds(30))
                .apiCallAttemptTimeout(Duration.ofSeconds(10))
                .build();
        this.client = S3Client.builder()
                .overrideConfiguration(timeouts)
                .endpointOverride(properties.endpoint())
                .region(region)
                .credentialsProvider(credentials)
                .serviceConfiguration(pathStyle)
                .build();
        this.presigner = S3Presigner.builder()
                .endpointOverride(properties.endpoint())
                .region(region)
                .credentialsProvider(credentials)
                .serviceConfiguration(pathStyle)
                .build();
        this.bucket = properties.bucket();
    }

    @Override
    public void write(String key, byte[] content) {
        client.putObject(p -> p.bucket(bucket).key(key).contentType(CONTENT_TYPE), RequestBody.fromBytes(content));
    }

    @Override
    public URI presignDownload(String key, String fileName, Duration ttl) {
        var request = presigner.presignGetObject(p -> p.signatureDuration(ttl)
                .getObjectRequest(g -> g.bucket(bucket)
                        .key(key)
                        .responseContentType(CONTENT_TYPE)
                        .responseContentDisposition("attachment; filename=\"" + fileName + "\"")));
        return URI.create(request.url().toString());
    }
}
