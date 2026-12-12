package ci.butiki.notifications.dispatch;

import static org.assertj.core.api.Assertions.assertThat;

import ci.butiki.notifications.SendResult;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DispatcherTest extends DispatchSupport {

    private Instant at(Object timestamp) {
        return ((Timestamp) timestamp).toInstant();
    }

    @Test
    void sendsAPendingSmsAndErasesPersonalData() {
        UUID id = enqueue(PHONE, "client@example.com");

        dispatcher.run();

        Map<String, Object> row = row(id);
        assertThat(row.get("status")).isEqualTo("SENT");
        assertThat(row.get("provider")).isEqualTo("fake");
        assertThat(row.get("provider_message_id")).isEqualTo("sms-1");
        assertThat(row.get("attempts")).isEqualTo(1);
        assertThat(row.get("sent_at")).isNotNull();
        assertThat(row.get("recipient")).isNull();
        assertThat(row.get("fallback_email")).isNull();
        assertThat(row.get("variables")).isNull();
        assertThat(row.get("lease_until")).isNull();
        assertThat((byte[]) row.get("recipient_hash")).isEqualTo(hasher.hash(PHONE));
        assertThat(row.get("recipient_hint")).isEqualTo("***78");
        assertThat(sms.sent).singleElement().satisfies(message -> {
            assertThat(message.to()).isEqualTo(PHONE);
            assertThat(message.senderName()).isEqualTo("Butiki");
            assertThat(message.text()).startsWith("Butiki : commande CMD-").endsWith("chez Chez Awa.");
        });
    }

    @Test
    void transientFailureIsRetriedLaterWithABackoffStoredInTheDatabase() {
        UUID id = enqueue(PHONE, null);
        sms.results.add(SendResult.transientFailure("http-503"));
        sms.results.add(SendResult.transientFailure("http-503"));

        dispatcher.run();

        Map<String, Object> row = row(id);
        assertThat(row.get("status")).isEqualTo("PENDING");
        assertThat(row.get("attempts")).isEqualTo(1);
        assertThat(row.get("last_error")).isEqualTo("http-503");
        assertThat(at(row.get("next_attempt_at"))).isEqualTo(clock.instant().plusSeconds(30));
        // Les données ne sont effacées qu'à l'état final.
        assertThat(row.get("recipient")).isEqualTo(PHONE);

        clock.advance(Duration.ofSeconds(29));
        dispatcher.run();
        assertThat(sms.sent).hasSize(1);

        clock.advance(Duration.ofSeconds(2));
        dispatcher.run();
        assertThat(sms.sent).hasSize(2);
        assertThat(at(row(id).get("next_attempt_at"))).isEqualTo(clock.instant().plus(Duration.ofMinutes(2)));

        clock.advance(Duration.ofMinutes(3));
        dispatcher.run();
        assertThat(row(id).get("status")).isEqualTo("SENT");
        assertThat(row(id).get("attempts")).isEqualTo(3);
    }

    @Test
    void unavailableProviderReschedulesWithoutCountingTheAttempt() {
        UUID id = enqueue(PHONE, null);
        sms.results.add(SendResult.unavailable("circuit-open"));

        dispatcher.run();

        Map<String, Object> row = row(id);
        assertThat(row.get("status")).isEqualTo("PENDING");
        assertThat(row.get("attempts")).isEqualTo(0);
        assertThat(row.get("last_error")).isEqualTo("circuit-open");
    }

    @Test
    void exhaustedAttemptsFallBackToEmailOnTheSameRow() {
        dispatcher = dispatcher(store, 20, 2);
        UUID id = enqueue(PHONE, "client@example.com");
        sms.results.add(SendResult.transientFailure("timeout"));
        sms.results.add(SendResult.transientFailure("timeout"));

        dispatcher.run();
        clock.advance(Duration.ofMinutes(1));
        dispatcher.run();

        Map<String, Object> row = row(id);
        assertThat(row.get("status")).isEqualTo("PENDING");
        assertThat(row.get("channel")).isEqualTo("EMAIL");
        assertThat(row.get("fallback_used")).isEqualTo(true);
        assertThat(row.get("attempts")).isEqualTo(0);
        assertThat(row.get("recipient")).isEqualTo("client@example.com");
        assertThat(row.get("recipient_hint")).isEqualTo("c***@example.com");
        assertThat((byte[]) row.get("recipient_hash")).isEqualTo(hasher.hash("client@example.com"));

        dispatcher.run();

        assertThat(row(id).get("status")).isEqualTo("SENT");
        assertThat(row(id).get("channel")).isEqualTo("EMAIL");
        assertThat(row(id).get("recipient")).isNull();
        assertThat(mail.sent).singleElement().satisfies(message -> {
            assertThat(message.to()).isEqualTo("client@example.com");
            assertThat(message.subject()).startsWith("Butiki : commande CMD-");
        });
    }

    @Test
    void permanentFailureFallsBackImmediately() {
        UUID id = enqueue(PHONE, "client@example.com");
        sms.results.add(SendResult.permanentFailure("http-400"));

        dispatcher.run();

        assertThat(row(id).get("channel")).isEqualTo("EMAIL");
        assertThat(row(id).get("status")).isEqualTo("PENDING");
        assertThat(row(id).get("last_error")).isEqualTo("http-400");
    }

    @Test
    void permanentFailureWithoutEmailIsFailedAndErased() {
        UUID id = enqueue(PHONE, null);
        sms.results.add(SendResult.permanentFailure("http-400"));

        dispatcher.run();

        Map<String, Object> row = row(id);
        assertThat(row.get("status")).isEqualTo("FAILED");
        assertThat(row.get("last_error")).isEqualTo("http-400");
        assertThat(row.get("recipient")).isNull();
        assertThat(row.get("variables")).isNull();
        assertThat(row.get("recipient_hint")).isEqualTo("***78");
    }

    @Test
    void countryWithoutSmsRouteIsSkippedOrFallsBack() {
        UUID skipped = enqueue("+221771234567", null);
        UUID fallback = enqueue("+221771234568", "client@example.com");

        dispatcher.run();

        assertThat(row(skipped).get("status")).isEqualTo("SKIPPED");
        assertThat(row(skipped).get("recipient")).isNull();
        assertThat(row(fallback).get("channel")).isEqualTo("EMAIL");
        assertThat(sms.sent).isEmpty();
    }

    @Test
    void messageIsNotSentAfterItsExpiry() {
        UUID id = enqueue(PHONE, "client@example.com", clock.instant().plus(Duration.ofHours(1)));
        clock.advance(Duration.ofHours(2));

        dispatcher.run();

        Map<String, Object> row = row(id);
        assertThat(row.get("status")).isEqualTo("FAILED");
        assertThat(row.get("last_error")).isEqualTo("expired");
        assertThat(row.get("recipient")).isNull();
        assertThat(sms.sent).isEmpty();
        assertThat(mail.sent).isEmpty();
    }

    @Test
    void sameDemandIsEnqueuedOnlyOnce() {
        UUID eventId = UUID.randomUUID();
        NewMessage message = new NewMessage(
                shopId,
                eventId,
                "test",
                "CUSTOMER",
                "fr",
                ci.butiki.notifications.Channel.SMS,
                1,
                PHONE,
                null,
                Map.of(),
                clock.instant().plusSeconds(60));

        assertThat(store.enqueue(message, clock.instant())).isTrue();
        assertThat(store.enqueue(message, clock.instant())).isFalse();
    }

    @Test
    void transactionalMessagesGoBeforeMarketingOnes() {
        UUID marketing = enqueue(PHONE, null);
        jdbc.update("update notifications.outgoing_messages set priority = 9 where id = ?", marketing);
        UUID transactional = enqueue("+2250712345679", null);

        dispatcher.run();

        assertThat(sms.sent).extracting(m -> m.to()).containsExactly("+2250712345679", PHONE);
        assertThat(row(transactional).get("status")).isEqualTo("SENT");
    }

    @Test
    void expiredLeaseLetsAnotherDispatcherResend() {
        UUID id = enqueue(PHONE, null);
        // Un répartiteur réserve le message puis plante : il reste SENDING.
        assertThat(store.reserve(10, Duration.ofMinutes(2), clock.instant())).hasSize(1);

        dispatcher.run();
        assertThat(sms.sent).isEmpty();

        clock.advance(Duration.ofMinutes(3));
        dispatcher.run();

        assertThat(sms.sent).hasSize(1);
        assertThat(row(id).get("status")).isEqualTo("SENT");
    }

    @Test
    void twoDispatchersInParallelSendEachMessageOnce() throws Exception {
        Set<UUID> ids = new HashSet<>();
        for (int i = 0; i < 60; i++) {
            ids.add(enqueue("+22507" + String.format("%08d", i), null));
        }
        var first = dispatcher(store, 5, 5);
        var second = dispatcher(new OutgoingMessageStore(jdbc, json, hasher), 5, 5);

        List<Thread> threads = new ArrayList<>();
        for (Dispatcher d : List.of(first, second)) {
            Thread thread = new Thread(() -> {
                for (int i = 0; i < 12; i++) {
                    d.run();
                }
            });
            threads.add(thread);
            thread.start();
        }
        for (Thread thread : threads) {
            thread.join(30_000);
        }

        assertThat(sms.sent).hasSize(60);
        assertThat(sms.sent.stream().map(m -> m.to()).distinct()).hasSize(60);
        assertThat(jdbc.queryForObject(
                        "select count(*) from notifications.outgoing_messages where status = 'SENT'", Integer.class))
                .isEqualTo(60);
    }

    @Test
    void gaugesReportTheAgeOfTheOldestPendingMessage() {
        enqueue(PHONE, null);
        clock.advance(Duration.ofSeconds(90));

        assertThat(store.oldestPendingAgeSeconds(ci.butiki.notifications.Channel.SMS, clock.instant()))
                .isBetween(89.0, 91.0);
        assertThat(store.oldestPendingAgeSeconds(ci.butiki.notifications.Channel.EMAIL, clock.instant()))
                .isZero();
        assertThat(meters.get("butiki.notifications.pending")
                        .tag("channel", "sms")
                        .gauge()
                        .value())
                .isGreaterThanOrEqualTo(0);
        assertThat(meters.get("butiki.notifications.dlq")
                        .tag("queue", "notifications.order-created.dlq")
                        .gauge()
                        .value())
                .isGreaterThanOrEqualTo(0);
    }

    @Test
    void messagesCounterTracksOutcomes() {
        double before = meters.counter(
                        "butiki.notifications.messages", "channel", "sms", "provider", "fake", "outcome", "sent")
                .count();
        enqueue(PHONE, null);

        dispatcher.run();

        assertThat(meters.get("butiki.notifications.messages")
                        .tags("channel", "sms", "provider", "fake", "outcome", "sent")
                        .counter()
                        .count())
                .isEqualTo(before + 1);
        assertThat(meters.get("butiki.notifications.send")
                        .tag("provider", "fake")
                        .timer()
                        .count())
                .isGreaterThanOrEqualTo(1);
    }
}
