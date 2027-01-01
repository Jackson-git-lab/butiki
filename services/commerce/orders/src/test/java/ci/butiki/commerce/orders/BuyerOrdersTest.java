package ci.butiki.commerce.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ci.butiki.commerce.tenancy.ShopDirectory;
import java.time.Instant;
import java.util.Currency;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;

class BuyerOrdersTest {

    private final OrderRepository repository = mock(OrderRepository.class);
    private final ShopDirectory directory = mock(ShopDirectory.class);
    private final PlatformTransactionManager transactions = mock(PlatformTransactionManager.class);
    private final BuyerOrders buyers = new BuyerOrders(repository, directory, transactions);

    private final UUID shopId = UUID.randomUUID();
    private final UUID account = UUID.randomUUID();

    @Test
    void anotherAccountSeesNothingOfTheOrder() {
        when(directory.publishedShopId("chez-awa")).thenReturn(Optional.of(shopId));
        when(transactions.getTransaction(any())).thenReturn(mock(TransactionStatus.class));
        Order order = order(UUID.randomUUID());
        when(repository.findById(new OrderKey(shopId, order.getId()))).thenReturn(Optional.of(order));

        assertThatThrownBy(() -> buyers.detail(account, " Chez-Awa ", order.getId()))
                .isInstanceOf(BuyerNotFoundException.class)
                .extracting(e -> ((BuyerNotFoundException) e).code())
                .isEqualTo("order.not-found");
    }

    @Test
    void theBuyerReadsTheirOwnOrder() {
        when(directory.publishedShopId("chez-awa")).thenReturn(Optional.of(shopId));
        when(transactions.getTransaction(any())).thenReturn(mock(TransactionStatus.class));
        Order order = order(account);
        when(repository.findById(new OrderKey(shopId, order.getId()))).thenReturn(Optional.of(order));

        assertThat(buyers.detail(account, "chez-awa", order.getId()).number()).isEqualTo("1001");
    }

    @Test
    void aShopThatIsNotOnlineIsUnknown() {
        when(directory.publishedShopId("fermee")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> buyers.addresses(account, "fermee"))
                .isInstanceOf(BuyerNotFoundException.class)
                .extracting(e -> ((BuyerNotFoundException) e).code())
                .isEqualTo("shop.not-found");
        verifyNoInteractions(repository);
    }

    @Test
    void aPendingSecondFactorShowsNothing() {
        BuyerOrders unused = mock(BuyerOrders.class);
        var controller = new BuyerOrderController(unused);
        Jwt pending = Jwt.withTokenValue("jeton")
                .header("alg", "RS256")
                .subject(account.toString())
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(60))
                .claim("mfa_pending", true)
                .build();

        assertThatThrownBy(() -> controller.list("chez-awa", 0, pending))
                .isInstanceOf(BuyerSecondFactorException.class);
        assertThatThrownBy(() -> controller.detail(UUID.randomUUID(), "chez-awa", pending))
                .isInstanceOf(BuyerSecondFactorException.class);
        assertThatThrownBy(() -> controller.addresses("chez-awa", pending))
                .isInstanceOf(BuyerSecondFactorException.class);
        verifyNoInteractions(unused);
    }

    private Order order(UUID buyer) {
        return new Order(
                shopId,
                "1001",
                PaymentMethod.CASH_ON_DELIVERY,
                new Customer(buyer, "+221771234567", "Awa"),
                List.of(new OrderLine(UUID.randomUUID(), null, "Pagne", null, 1, 5_000)),
                0,
                Currency.getInstance("XOF"),
                Instant.now());
    }
}
