package ci.butiki.commerce;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ci.butiki.commerce.catalog.ImageIntake;
import ci.butiki.commerce.media.MediaIntake;
import ci.butiki.commerce.media.MediaRejectedException;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class MediaImageIntakeTest {

    private final UUID shop = UUID.randomUUID();
    private final byte[] content = {1, 2, 3};
    private final MediaIntake media = mock(MediaIntake.class);
    private final MediaImageIntake intake = new MediaImageIntake(media);

    @Test
    void turnsAStoredMediaIntoAProductImage() {
        var id = UUID.randomUUID();
        when(media.store(shop, content)).thenReturn(new MediaIntake.Stored(id, "https://img.butiki.ci/a.webp", "s"));

        var image = intake.store(shop, content);

        assertThat(image.mediaId()).isEqualTo(id);
        assertThat(image.url()).isEqualTo("https://img.butiki.ci/a.webp");
        assertThat(image.srcset()).isEqualTo("s");
    }

    @Test
    void translatesMediaRefusals() {
        when(media.store(shop, content))
                .thenThrow(new MediaRejectedException(MediaRejectedException.Reason.TOO_LARGE))
                .thenThrow(new MediaRejectedException(MediaRejectedException.Reason.UNSUPPORTED_TYPE));

        assertThatThrownBy(() -> intake.store(shop, content))
                .isInstanceOfSatisfying(
                        ImageIntake.Rejected.class,
                        e -> assertThat(e.tooLarge()).isTrue());
        assertThatThrownBy(() -> intake.store(shop, content))
                .isInstanceOfSatisfying(
                        ImageIntake.Rejected.class,
                        e -> assertThat(e.tooLarge()).isFalse());
    }
}
