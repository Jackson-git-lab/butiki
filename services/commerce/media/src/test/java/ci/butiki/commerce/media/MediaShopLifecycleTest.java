package ci.butiki.commerce.media;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;

/** Photos d'une boutique fermée : les fichiers puis la ligne ; une panne du stockage laisse la ligne. */
class MediaShopLifecycleTest {

    private final UUID shopId = UUID.randomUUID();
    private final MediaRepository repository = mock(MediaRepository.class);
    private final MediaStorage storage = mock(MediaStorage.class);
    private final MediaShopLifecycle lifecycle =
            new MediaShopLifecycle(repository, storage, mock(PlatformTransactionManager.class));
    private final Media photo = new Media(shopId, "image/jpeg", 1_000);

    @Test
    void theFilesThenTheRowAreDeleted() {
        when(repository.findAll()).thenReturn(List.of(photo));

        assertThat(lifecycle.purge(shopId)).isTrue();

        verify(storage).delete(photo.originalKey());
        verify(repository).delete(photo);
    }

    @Test
    void theRowStaysWhenTheStorageFails() {
        when(repository.findAll()).thenReturn(List.of(photo));
        doThrow(new IllegalStateException("stockage indisponible"))
                .when(storage)
                .delete(any());

        assertThatThrownBy(() -> lifecycle.purge(shopId)).isInstanceOf(IllegalStateException.class);

        verify(repository, never()).delete(any(Media.class));
    }
}
