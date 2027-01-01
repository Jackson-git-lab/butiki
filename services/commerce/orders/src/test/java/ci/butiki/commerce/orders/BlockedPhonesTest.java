package ci.butiki.commerce.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ci.butiki.commerce.tenancy.ShopContext;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class BlockedPhonesTest {

    private static final String PHONE = "+2250712345678";

    private final BlockedPhoneRepository repository = mock(BlockedPhoneRepository.class);
    private final BlockedPhones blockedPhones = new BlockedPhones(repository);
    private final UUID shopId = UUID.randomUUID();

    @Test
    void theNumberIsNormalizedBeforeBeingBlocked() {
        var block = new BlockedPhone(shopId, UUID.randomUUID(), PHONE, Instant.parse("2026-12-30T10:00:00Z"));
        when(repository.insert(eq(shopId), any(), eq(PHONE))).thenReturn(1);
        when(repository.findByPhone(PHONE)).thenReturn(Optional.of(block));

        var blocking = ShopContext.run(shopId, () -> blockedPhones.block("07 12 34 56 78"));

        assertThat(blocking.created()).isTrue();
        assertThat(blocking.block().phone()).isEqualTo(PHONE);
    }

    @Test
    void blockingAgainReturnsTheExistingBlock() {
        var block = new BlockedPhone(shopId, UUID.randomUUID(), PHONE, Instant.parse("2026-12-30T10:00:00Z"));
        when(repository.findByPhone(PHONE)).thenReturn(Optional.of(block));

        var blocking = ShopContext.run(shopId, () -> blockedPhones.block(PHONE));

        assertThat(blocking.created()).isFalse();
        assertThat(blocking.block().id()).isEqualTo(block.getId());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"abc", "12345", ErasedCustomer.PHONE})
    void anInvalidNumberIsRefused(String raw) {
        assertThatThrownBy(() -> ShopContext.run(shopId, () -> blockedPhones.block(raw)))
                .isInstanceOf(InvalidBlockedPhoneException.class);
        verify(repository, never()).insert(any(), any(), anyString());
    }

    @Test
    void forgettingWithoutANumberDeletesNothing() {
        ShopContext.run(shopId, () -> blockedPhones.forget(null));

        verify(repository, never()).deletePhone(any(), any());
    }
}
