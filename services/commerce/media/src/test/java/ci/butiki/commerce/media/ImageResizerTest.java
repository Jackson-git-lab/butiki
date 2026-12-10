package ci.butiki.commerce.media;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.util.List;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class ImageResizerTest {

    private final ImageResizer resizer = new ImageResizer(40_000_000, 0.8f);

    @Test
    void producesWebpAtEachWidthWithoutUpscaling() throws Exception {
        var result = resizer.resize(Images.png(1000, 500), List.of(1600, 320, 640));

        assertThat(result.width()).isEqualTo(1000);
        assertThat(result.height()).isEqualTo(500);
        assertThat(result.sizes()).extracting(ImageResizer.Resized::width).containsExactly(320, 640);
        var small =
                ImageIO.read(new ByteArrayInputStream(result.sizes().getFirst().webp()));
        assertThat(small.getWidth()).isEqualTo(320);
        assertThat(small.getHeight()).isEqualTo(160);
        assertThat(new String(result.sizes().getFirst().webp(), 8, 4)).isEqualTo("WEBP");
    }

    @Test
    void aSmallImageKeepsItsOwnWidth() {
        var result = resizer.resize(Images.png(200, 200), List.of(320, 640));

        assertThat(result.sizes()).extracting(ImageResizer.Resized::width).containsExactly(200);
    }

    @Test
    void refusesDecompressionBombsAndGarbage() {
        var strict = new ImageResizer(100, 0.8f);

        assertThatThrownBy(() -> strict.resize(Images.png(20, 20), List.of(320)))
                .isInstanceOf(ImageResizer.UnreadableImageException.class)
                .hasMessageContaining("pixels");
        assertThatThrownBy(() -> resizer.resize("pas une image".getBytes(), List.of(320)))
                .isInstanceOf(ImageResizer.UnreadableImageException.class);
    }
}
