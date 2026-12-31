package ci.butiki.commerce.media;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ci.butiki.commerce.media.MediaRejectedException.Reason;
import ci.butiki.commerce.tenancy.ShopDirectory;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Image déjà en mémoire (import de produits) : type lu dans les octets, traitement immédiat. */
class MediaImportsTest {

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
            100_000,
            40_000_000,
            Duration.ofMinutes(10),
            List.of(320, 640),
            0.8f);
    private MediaImports imports;

    @BeforeEach
    void setUp() {
        when(repository.save(any())).thenAnswer(call -> {
            Media m = call.getArgument(0);
            rows.put(new Media.Key(m.getShopId(), m.getId()), m);
            return m;
        });
        when(repository.findById(any())).thenAnswer(call -> Optional.ofNullable(rows.get(call.getArgument(0))));
        var processor = new MediaProcessor(
                repository,
                storage,
                new ImageResizer(properties.maxPixels(), properties.quality()),
                properties,
                new TransactionTemplate(mock(PlatformTransactionManager.class)),
                Runnable::run);
        var uploads = new MediaUploads(
                repository, storage, processor, properties, Clock.systemUTC(), mock(ShopDirectory.class));
        imports = new MediaImports(repository, storage, processor, uploads, properties);
    }

    @Test
    void storesAndProcessesAnImageImmediately() {
        var stored = imports.store(shopId, Images.png(800, 400));

        assertThat(stored.url())
                .isEqualTo("https://img.butiki.ci/shops/" + shopId + "/media/" + stored.mediaId() + "/v1/640.webp");
        assertThat(stored.srcset()).contains(" 320w, ").endsWith(" 640w");
        assertThat(rows.get(new Media.Key(shopId, stored.mediaId())).getStatus())
                .isEqualTo(MediaStatus.READY);
    }

    @Test
    void readsTheTypeInTheBytesNeverInAName() {
        assertThat(MediaImports.sniff(Images.png(2, 2))).isEqualTo("image/png");
        assertThat(MediaImports.sniff(new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0}))
                .isEqualTo("image/jpeg");
        assertThat(MediaImports.sniff("RIFF\0\0\0\0WEBPVP8 ".getBytes())).isEqualTo("image/webp");
        assertThat(MediaImports.sniff("GIF89a......".getBytes())).isNull();
        assertThat(MediaImports.sniff("<svg xmlns=\"http://www.w3.org/2000/svg\"/>".getBytes()))
                .isNull();
        assertThat(MediaImports.sniff("<?php echo 1;".getBytes())).isNull();
        assertThat(MediaImports.sniff(new byte[0])).isNull();
    }

    @Test
    void refusesOtherTypes() {
        assertThatThrownBy(() -> imports.store(shopId, "GIF89a............".getBytes()))
                .isInstanceOfSatisfying(
                        MediaRejectedException.class,
                        e -> assertThat(e.reason()).isEqualTo(Reason.UNSUPPORTED_TYPE));
        assertThat(storage.files).isEmpty();
    }

    @Test
    void refusesWhatTheManualUploadWouldRefuse() {
        byte[] big = new byte[100_001];
        System.arraycopy(Images.png(2, 2), 0, big, 0, 8);

        assertThatThrownBy(() -> imports.store(shopId, big))
                .isInstanceOfSatisfying(
                        MediaRejectedException.class,
                        e -> assertThat(e.reason()).isEqualTo(Reason.TOO_LARGE));
    }

    @Test
    void anUndecodableImageIsRefusedAndDeleted() {
        byte[] fake = new byte[200];
        System.arraycopy(Images.png(2, 2), 0, fake, 0, 8);

        assertThatThrownBy(() -> imports.store(shopId, fake))
                .isInstanceOfSatisfying(
                        MediaRejectedException.class,
                        e -> assertThat(e.reason()).isEqualTo(Reason.UNSUPPORTED_TYPE));
        assertThat(storage.files).isEmpty();
    }
}
