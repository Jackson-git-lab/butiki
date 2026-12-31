package ci.butiki.commerce.privacy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ci.butiki.commerce.orders.SubjectErasure;
import ci.butiki.commerce.shop.AccountEvents;
import ci.butiki.commerce.shop.OwnedShops;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** Réponses de Commerce à une suppression de compte, et ce qui se passe quand une étape tombe en panne. */
class AccountErasureTest {

    private final ErasureSubjects subjects = mock(ErasureSubjects.class);
    private final OwnedShops shops = mock(OwnedShops.class);
    private final SubjectErasure orders = mock(SubjectErasure.class);
    private final AccountEvents events = mock(AccountEvents.class);
    private final AccountErasure erasure = new AccountErasure(subjects, shops, orders, events);

    private final UUID request = UUID.randomUUID();
    private final UUID account = UUID.randomUUID();
    private final UUID shop = UUID.randomUUID();

    @BeforeEach
    void subject() {
        when(subjects.find(request))
                .thenReturn(Optional.of(
                        new SubjectLookup.Subject(account, "+2250701020304", "awa@example.com", List.of(shop))));
        closure(true, true, false);
    }

    private void closure(boolean closed, boolean purged, boolean banned) {
        when(shops.closureOf(shop, account))
                .thenReturn(Optional.of(new OwnedShops.ClosureState(closed, purged, banned)));
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> reply() {
        ArgumentCaptor<Map<String, Object>> data = ArgumentCaptor.forClass(Map.class);
        verify(events).publish(org.mockito.ArgumentMatchers.eq(AccountErasure.PROCESSED_EVENT), data.capture());
        return data.getValue();
    }

    @Test
    void erasesThenAnswersDone() {
        when(orders.erase(account, "+2250701020304", "awa@example.com")).thenReturn(true);

        erasure.process(request, account);

        assertThat(reply()).containsEntry("outcome", "DONE").containsEntry("bannedMerchant", false);
    }

    @Test
    void aBannedShopIsSaid() {
        closure(true, true, true);
        when(orders.erase(any(), any(), any())).thenReturn(true);

        erasure.process(request, account);

        assertThat(reply()).containsEntry("bannedMerchant", true);
    }

    @Test
    void anOpenShopRefusesWithoutErasing() {
        closure(false, false, false);

        erasure.process(request, account);

        assertThat(reply()).containsEntry("outcome", "REFUSED").containsEntry("reasons", List.of("shop-open"));
        verify(orders, never()).erase(any(), any(), any());
    }

    @Test
    void aClosedShopNotYetPurgedRefuses() {
        closure(true, false, false);

        erasure.process(request, account);

        assertThat(reply()).containsEntry("reasons", List.of("shop-not-purged"));
        verify(orders, never()).erase(any(), any(), any());
    }

    @Test
    void anOrderInProgressMakesItWait() {
        when(orders.erase(any(), any(), any())).thenReturn(false);

        erasure.process(request, account);

        assertThat(reply()).containsEntry("outcome", "WAITING").containsEntry("reasons", List.of("orders-in-progress"));
    }

    @Test
    void aCancelledOrFinishedRequestIsIgnored() {
        when(subjects.find(request)).thenReturn(Optional.empty());

        erasure.process(request, account);

        verify(orders, never()).erase(any(), any(), any());
        verify(events, never()).publish(any(), any());
    }

    @Test
    void anUnreachableIdentityErasesNothing() {
        when(subjects.find(request)).thenThrow(new SubjectLookup.UnavailableException(new RuntimeException()));

        assertThatThrownBy(() -> erasure.process(request, account))
                .isInstanceOf(SubjectLookup.UnavailableException.class);

        verify(orders, never()).erase(any(), any(), any());
        verify(events, never()).publish(any(), any());
    }

    @Test
    void aFailureDuringTheErasureAnswersNothingAndTheRedeliveryFinishes() {
        when(orders.erase(any(), any(), any()))
                .thenThrow(new IllegalStateException("panne"))
                .thenReturn(true);

        assertThatThrownBy(() -> erasure.process(request, account)).hasMessage("panne");
        verify(events, never()).publish(any(), any());

        erasure.process(request, account);
        assertThat(reply()).containsEntry("outcome", "DONE");
    }

    @Test
    void aFailureWhileAnsweringFailsTheMessage() {
        when(orders.erase(any(), any(), any())).thenReturn(true);
        doThrow(new IllegalStateException("outbox")).when(events).publish(any(), any());

        assertThatThrownBy(() -> erasure.process(request, account)).hasMessage("outbox");
    }

    @Test
    void aSecondDeliveryGivesTheSameAnswer() {
        when(orders.erase(any(), any(), any())).thenReturn(true);

        erasure.process(request, account);
        erasure.process(request, account);

        verify(events, times(2)).publish(any(), any());
    }
}
