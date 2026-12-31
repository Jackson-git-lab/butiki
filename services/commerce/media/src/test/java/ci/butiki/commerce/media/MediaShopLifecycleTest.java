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

/** Photos d'une boutique fermée : les fichiers puis les lignes ; une panne du stockage laisse les lignes. */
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
        when(storage.keys("shops/" + shopId + "/media/")).thenReturn(List.of(photo.originalKey()));

        assertThat(lifecycle.purge(shopId)).isTrue();

        verify(storage).delete(photo.originalKey());
        verify(repository).deleteAll(List.of(photo));
    }

    /** Un traitement interrompu laisse des tailles que la ligne ne liste pas : seul le préfixe les retrouve. */
    @Test
    void theWholeShopPrefixIsEmptiedAndNothingElse() {
        var files = new InMemoryMediaStorage();
        var other = "shops/" + UUID.randomUUID() + "/media/x/v1/320.webp";
        photo.failed("processing-error");
        files.files.put(photo.originalKey(), new byte[1]);
        files.files.put(photo.sizeKey(320), new byte[1]);
        files.files.put("shops/" + shopId + "/media/sans-ligne/v1/640.webp", new byte[1]);
        files.files.put(other, new byte[1]);
        when(repository.findAll()).thenReturn(List.of(photo));

        new MediaShopLifecycle(repository, files, mock(PlatformTransactionManager.class)).purge(shopId);

        assertThat(files.files).containsOnlyKeys(other);
    }

    @Test
    void theRowStaysWhenTheStorageFails() {
        when(storage.keys("shops/" + shopId + "/media/")).thenReturn(List.of(photo.originalKey()));
        doThrow(new IllegalStateException("stockage indisponible"))
                .when(storage)
                .delete(any());

        assertThatThrownBy(() -> lifecycle.purge(shopId)).isInstanceOf(IllegalStateException.class);

        verify(repository, never()).deleteAll(any());
    }
}
