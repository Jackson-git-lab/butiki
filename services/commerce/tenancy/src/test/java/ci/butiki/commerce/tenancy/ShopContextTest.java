package ci.butiki.commerce.tenancy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronizationManager;

class ShopContextTest {

    private final UUID shopA = Ids.next();
    private final UUID shopB = Ids.next();

    @AfterEach
    void reset() {
        ShopContext.clear();
        TransactionSynchronizationManager.setActualTransactionActive(false);
    }

    @Test
    void noShopByDefault() {
        assertThat(ShopContext.current()).isEmpty();
        assertThatThrownBy(ShopContext::require).isInstanceOf(NoShopSelectedException.class);
        assertThatThrownBy(() -> new CurrentShop().get()).isInstanceOf(NoShopSelectedException.class);
    }

    @Test
    void runSetsTheShopThenRestoresThePreviousOne() {
        ShopContext.run(shopA, () -> {
            assertThat(new CurrentShop().get()).isEqualTo(shopA);
            ShopContext.run(shopB, () -> assertThat(ShopContext.require()).isEqualTo(shopB));
            assertThat(ShopContext.require()).isEqualTo(shopA);
        });

        assertThat(ShopContext.current()).isEmpty();
    }

    @Test
    void restoresEvenWhenTheWorkFails() {
        assertThatThrownBy(() -> ShopContext.run(shopA, () -> {
                    throw new IllegalArgumentException("échec");
                }))
                .hasMessage("échec");

        assertThat(ShopContext.current()).isEmpty();
    }

    @Test
    void refusesToSwitchShopInsideATransaction() {
        ShopContext.run(shopA, () -> {
            TransactionSynchronizationManager.setActualTransactionActive(true);

            assertThat(ShopContext.run(shopA, () -> "même boutique")).isEqualTo("même boutique");
            assertThatThrownBy(() -> ShopContext.run(shopB, () -> {}))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("transaction");
        });
    }
}
