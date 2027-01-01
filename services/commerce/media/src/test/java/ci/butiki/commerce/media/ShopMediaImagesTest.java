package ci.butiki.commerce.media;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ci.butiki.commerce.tenancy.ShopContext;
import java.net.URI;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ShopMediaImagesTest {

    private final UUID shopId = UUID.randomUUID();
    private final MediaRepository media = mock(MediaRepository.class);
    private final MediaUploads uploads = mock(MediaUploads.class);
    private final ShopMediaImages images = new ShopMediaImages(media, uploads);

    @Test
    void onlyAReadyImageOfTheShopHasAddresses() {
        var item = new Media(shopId, "image/png", 10);
        when(media.findById(new Media.Key(shopId, item.getId()))).thenReturn(Optional.of(item));
        when(uploads.url(any(), anyInt()))
                .thenAnswer(call -> URI.create("https://img.test/" + call.getArgument(1) + ".webp"));

        assertThat(ShopContext.run(shopId, () -> images.ready(item.getId()))).isEmpty();

        item.ready(800, 400, List.of(320, 640));

        var ready = ShopContext.run(shopId, () -> images.ready(item.getId())).orElseThrow();
        assertThat(ready.url()).isEqualTo("https://img.test/640.webp");
        assertThat(ready.srcset()).isEqualTo("https://img.test/320.webp 320w, https://img.test/640.webp 640w");
        assertThat(ShopContext.run(shopId, () -> images.ready(UUID.randomUUID())))
                .isEmpty();
    }
}
