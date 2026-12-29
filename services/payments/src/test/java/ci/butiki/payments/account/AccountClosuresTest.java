package ci.butiki.payments.account;

import static org.mockito.Answers.RETURNS_DEEP_STUBS;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ci.butiki.payments.jeko.JekoException;
import ci.butiki.payments.jeko.JekoPartner;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** L'ordre des étapes : rien chez Jèko ni en base tant que l'argent n'est pas soldé. */
class AccountClosuresTest {

    private final AccountClosureStore store = mock(AccountClosureStore.class);
    private final MerchantAccountStore accounts = mock(MerchantAccountStore.class);
    private final JekoPartner partner = mock(JekoPartner.class);
    private final AccountProperties properties = mock(AccountProperties.class, RETURNS_DEEP_STUBS);
    private final AccountClosures closures =
            new AccountClosures(store, accounts, partner, properties, Duration.ofMinutes(10));

    private final UUID shopId = UUID.randomUUID();
    private final MerchantAccount account = new MerchantAccount(shopId, "CI", 1);

    @BeforeEach
    void due() {
        account.businessId = "biz-1";
        when(store.claimDue(any(), eq(20))).thenReturn(List.of(shopId));
        when(accounts.find(shopId)).thenReturn(Optional.of(account));
        when(accounts.claim(eq(shopId), any())).thenReturn(Optional.of(account));
    }

    @Test
    void moneyStillInProgressLeavesEverythingInPlace() {
        when(store.pending(shopId)).thenReturn(new AccountClosureStore.Pending(false, false, true, false));

        closures.processDue();

        verifyNoInteractions(partner);
        verify(store, never()).close(any());
        verify(accounts).release(account);
    }

    @Test
    void theWebhooksAreRemovedBeforeTheKeys() {
        settled();
        when(partner.webhookSubscriptionIds("biz-1")).thenReturn(List.of("abo-1"));

        closures.processDue();

        var order = inOrder(partner, store, accounts);
        order.verify(partner).deleteWebhookSubscription("biz-1", "abo-1");
        order.verify(store).close(account);
        order.verify(accounts).release(account);
    }

    @Test
    void theKeysStayWhileJekoFails() {
        settled();
        when(partner.webhookSubscriptionIds("biz-1")).thenThrow(mock(JekoException.class));

        closures.processDue();

        verify(store, never()).close(any());
        verify(accounts).release(account);
    }

    @Test
    void aBusyAccountIsLeftForLater() {
        when(accounts.claim(eq(shopId), any())).thenReturn(Optional.empty());

        closures.processDue();

        verifyNoInteractions(partner);
        verify(store, never()).close(any());
        verify(store, never()).completeWithoutAccount(any());
    }

    @Test
    void aShopWithoutAccountIsOnlyConfirmed() {
        when(accounts.find(shopId)).thenReturn(Optional.empty());

        closures.processDue();

        verify(store).completeWithoutAccount(shopId);
        verifyNoInteractions(partner);
    }

    private void settled() {
        when(store.pending(shopId)).thenReturn(new AccountClosureStore.Pending(false, false, false, false));
    }
}
