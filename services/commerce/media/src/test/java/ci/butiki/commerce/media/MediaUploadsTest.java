package ci.butiki.commerce.media;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ci.butiki.commerce.media.MediaRejectedException.Reason;
import ci.butiki.commerce.tenancy.ShopContext;
import ci.butiki.commerce.tenancy.ShopDirectory;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Envoi, confirmation et traitement, avec un dépôt et un stockage en mémoire. */
class MediaUploadsTest {

    private final UUID shopId = UUID.randomUUID();
    private final Map<Media.Key, Media> rows = new HashMap<>();
    private final MediaRepository repository = mock(MediaRepository.class);
    private final InMemoryMediaStorage storage = new InMemoryMediaStorage();
    private final MediaProperties properties = new MediaProperties(
            URI.create("http://localhost:3900"),
            URI.create("http://localhost:3900"),
            "garage",
            "butiki-media",
            null,
            null,
            URI.create("https://img.butiki.ci/"),
            1_000_000,
            40_000_000,
            Duration.ofMinutes(10),
            List.of(320, 640),
            0.8f);
    private final MediaProcessor processor = new MediaProcessor(
            repository,
            storage,
            new ImageResizer(properties.maxPixels(), properties.quality()),
            properties,
            new TransactionTemplate(mock(PlatformTransactionManager.class)),
            Runnable::run);
    private final ShopDirectory shops = mock(ShopDirectory.class);
    private final MediaUploads uploads = new MediaUploads(
            repository,
            storage,
            processor,
            properties,
            Clock.fixed(Instant.parse("2026-12-10T10:00:00Z"), ZoneOffset.UTC),
            shops);
    private final MediaController controller = new MediaController(uploads);

    @BeforeEach
    void repository() {
        when(repository.save(any())).thenAnswer(call -> {
            Media m = call.getArgument(0);
            rows.put(new Media.Key(m.getShopId(), m.getId()), m);
            return m;
        });
        when(repository.findById(any())).thenAnswer(call -> Optional.ofNullable(rows.get(call.getArgument(0))));
    }

    @Test
    void nothingIsUploadedToAClosedShop() {
        when(shops.isClosed(shopId)).thenReturn(true);

        assertThatThrownBy(() -> inShop(() -> uploads.start("image/jpeg", 1_000)))
                .isInstanceOfSatisfying(
                        MediaRejectedException.class,
                        e -> assertThat(e.reason()).isEqualTo(MediaRejectedException.Reason.SHOP_CLOSED));
        assertThat(rows).isEmpty();
    }

    private <T> T inShop(Supplier<T> work) {
        return ShopContext.run(shopId, work);
    }

    @Test
    void uploadThenCompleteProducesImmutableWebpSizes() {
        byte[] png = Images.png(800, 400);
        var started = inShop(
                () -> controller.startMediaUpload(shopId, new MediaController.UploadRequest("image/png", png.length)));
        assertThat(started.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        var upload = started.getBody();
        assertThat(upload.uploadUrl().toString()).contains("X-Amz-Signature");
        assertThat(upload.headers()).containsEntry("Content-Type", "image/png");
        assertThat(upload.expiresAt()).isEqualTo(Instant.parse("2026-12-10T10:10:00Z"));

        assertThatThrownBy(() -> inShop(() -> uploads.complete(upload.mediaId())))
                .as("fichier pas encore envoyé")
                .isInstanceOfSatisfying(
                        MediaRejectedException.class,
                        e -> assertThat(e.reason()).isEqualTo(Reason.NOT_UPLOADED));

        storage.files.put("shops/" + shopId + "/media/" + upload.mediaId() + "/original", png);
        inShop(() -> controller.completeMediaUpload(shopId, upload.mediaId()));

        var media = inShop(() -> controller.getMedia(shopId, upload.mediaId()));
        assertThat(media.status()).isEqualTo(MediaStatus.READY);
        assertThat(media.width()).isEqualTo(800);
        assertThat(media.sizes()).extracting(MediaController.Size::width).containsExactly(320, 640);
        String key320 = "shops/" + shopId + "/media/" + upload.mediaId() + "/v1/320.webp";
        assertThat(media.srcset()).startsWith("https://img.butiki.ci/" + key320 + " 320w, ");
        assertThat(storage.cacheControl.get(key320)).isEqualTo(MediaProcessor.IMMUTABLE);
        assertThat(storage.files)
                .as("original effacé après traitement")
                .doesNotContainKey("shops/" + shopId + "/media/" + upload.mediaId() + "/original");

        assertThat(inShop(() -> uploads.complete(upload.mediaId())).getStatus())
                .as("confirmer deux fois ne relance rien")
                .isEqualTo(MediaStatus.READY);
    }

    @Test
    void anUnreadableFileFailsAndIsDeleted() {
        byte[] garbage = "pas une image".getBytes();
        var upload = inShop(() -> uploads.start("image/jpeg", garbage.length));
        String key = upload.media().originalKey();
        storage.files.put(key, garbage);

        inShop(() -> uploads.complete(upload.media().getId()));

        var media = inShop(() -> controller.getMedia(shopId, upload.media().getId()));
        assertThat(media.status()).isEqualTo(MediaStatus.FAILED);
        assertThat(media.failureReason()).isEqualTo("unreadable");
        assertThat(media.srcset()).isNull();
        assertThat(storage.files).doesNotContainKey(key);
    }

    @Test
    void refusesOtherTypesAndHeavyFiles() {
        assertThatThrownBy(() -> inShop(() -> uploads.start("image/gif", 10)))
                .isInstanceOfSatisfying(
                        MediaRejectedException.class,
                        e -> assertThat(e.reason()).isEqualTo(Reason.UNSUPPORTED_TYPE));
        assertThatThrownBy(() -> inShop(() -> uploads.start("image/png", 2_000_000)))
                .isInstanceOfSatisfying(
                        MediaRejectedException.class,
                        e -> assertThat(e.reason()).isEqualTo(Reason.TOO_LARGE));
        assertThatThrownBy(() -> inShop(() -> uploads.get(UUID.randomUUID())))
                .isInstanceOfSatisfying(
                        MediaRejectedException.class,
                        e -> assertThat(e.reason()).isEqualTo(Reason.NOT_FOUND));

        var errors = new MediaErrors();
        for (Reason reason : Reason.values()) {
            assertThat(errors.rejected(new MediaRejectedException(reason))
                            .getBody()
                            .getProperties())
                    .containsKey("code");
        }
    }

    @Test
    void s3UploadUrlIsSignedForTheTypeAndSize() {
        var withKeys = new MediaProperties(
                URI.create("http://garage:3900"),
                URI.create("https://media.butiki.test"),
                "garage",
                "butiki-media",
                "GK0123456789abcdef01234567",
                "0".repeat(64),
                URI.create("http://localhost:3902"),
                1_000_000,
                40_000_000,
                Duration.ofMinutes(10),
                List.of(320),
                0.8f);

        URI url = new S3MediaStorage(withKeys)
                .presignUpload("shops/a/media/b/original", "image/png", 1234, Duration.ofMinutes(10));

        assertThat(url.toString())
                .startsWith("https://media.butiki.test/butiki-media/shops/a/media/b/original?")
                .contains("X-Amz-Signature=")
                .contains("X-Amz-SignedHeaders=content-length%3Bcontent-type%3Bhost");
    }
}
