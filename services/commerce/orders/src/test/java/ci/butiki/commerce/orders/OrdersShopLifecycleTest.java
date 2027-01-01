package ci.butiki.commerce.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Collections;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Commandes d'une boutique fermée : ce qui retient la fermeture, puis l'effacement par lots. */
class OrdersShopLifecycleTest {

    private final UUID shopId = UUID.randomUUID();
    private final OrderRepository orders = mock(OrderRepository.class);
    private final MerchantCustomers customers = mock(MerchantCustomers.class);
    private final BlockedPhones blockedPhones = mock(BlockedPhones.class);
    private final PickupPoints pickupPoints = mock(PickupPoints.class);
    private final OrdersShopLifecycle lifecycle =
            new OrdersShopLifecycle(orders, customers, blockedPhones, pickupPoints);

    @Test
    void anOrderInProgressBlocksTheClosure() {
        assertThat(lifecycle.blocksClosure(shopId)).isFalse();

        when(orders.existsByStatusIn(OrderStatus.IN_PROGRESS)).thenReturn(true);

        assertThat(lifecycle.blocksClosure(shopId)).isTrue();
    }

    @Test
    void nothingIsErasedWhileAnOrderIsInProgress() {
        when(customers.hasOrdersInProgress()).thenReturn(true);

        assertThat(lifecycle.purge(shopId)).isFalse();

        verify(customers, never()).erase(any());
        verify(customers, never()).eraseUnattachedOrders(anyInt());
        verify(blockedPhones, never()).forgetAll();
    }

    @Test
    void customersThenOrdersWithoutACustomerAreErasedInBatches() {
        List<UUID> full = Collections.nCopies(100, UUID.randomUUID());
        UUID last = UUID.randomUUID();
        when(customers.customersToErase(100)).thenReturn(full, List.of(last));
        when(customers.eraseUnattachedOrders(100)).thenReturn(100, 3);

        assertThat(lifecycle.purge(shopId)).isTrue();

        verify(customers, times(101)).erase(any());
        verify(customers).erase(last);
        verify(customers, times(2)).eraseUnattachedOrders(100);
        verify(blockedPhones).forgetAll();
        verify(pickupPoints).forgetAll();
    }
}
