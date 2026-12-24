package ci.butiki.payments.webhook;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Traite les webhooks reçus, à part de leur réception. Un webhook ne fait qu'accélérer : après quelques essais il est
 * abandonné, les lectures planifiées trouvent le résultat sans lui. Un traitement qui n'a pas de lecture planifiée réagit
 * dans {@link JekoEventHandler#abandoned}.
 */
@Component
class WebhookJob {

    private static final Logger LOG = LoggerFactory.getLogger(WebhookJob.class);
    private static final int BATCH = 20;
    private static final Duration LEASE = Duration.ofMinutes(1);
    private static final Duration RETENTION = Duration.ofDays(30);
    private static final List<Duration> RETRIES =
            List.of(Duration.ofSeconds(5), Duration.ofSeconds(30), Duration.ofMinutes(2), Duration.ofMinutes(10));

    private final WebhookInbox inbox;
    private final Map<String, List<JekoEventHandler>> handlers;
    private final JsonMapper json;
    private final Clock clock;

    WebhookJob(WebhookInbox inbox, List<JekoEventHandler> handlers, JsonMapper json, Clock clock) {
        this.inbox = inbox;
        this.handlers = handlers.stream().collect(Collectors.groupingBy(JekoEventHandler::event));
        this.json = json;
        this.clock = clock;
    }

    @Scheduled(
            fixedDelayString = "${butiki.payments.webhook.poll-delay:1s}",
            initialDelayString = "${butiki.payments.webhook.poll-delay:1s}")
    void processDue() {
        for (int i = 0; i < BATCH; i++) {
            var entry = inbox.claimDue(LEASE);
            if (entry.isEmpty()) {
                return;
            }
            process(entry.get());
        }
    }

    @Scheduled(fixedDelayString = "1h", initialDelayString = "2m")
    void purge() {
        inbox.purge(clock.instant().minus(RETENTION));
    }

    private void process(WebhookInbox.Entry entry) {
        String error = "unresolved";
        try {
            // Un type sans traitement est simplement classé. Chaque traitement ignore ce qui n'est pas à lui.
            boolean handled = true;
            for (JekoEventHandler handler : handlers.getOrDefault(entry.event(), List.of())) {
                handled &= handler.handle(entry.shopId(), json.readTree(entry.body()));
            }
            if (handled) {
                inbox.done(entry, null);
                return;
            }
        } catch (RuntimeException e) {
            LOG.error("Webhook {} non traité", entry.id(), e);
            error = e.getClass().getSimpleName();
        }
        if (entry.attempts() > RETRIES.size()) {
            abandon(entry);
            inbox.done(entry, error);
        } else {
            inbox.postpone(entry, RETRIES.get(entry.attempts() - 1), error);
        }
    }

    private void abandon(WebhookInbox.Entry entry) {
        for (JekoEventHandler handler : handlers.getOrDefault(entry.event(), List.of())) {
            try {
                handler.abandoned(entry.shopId(), json.readTree(entry.body()));
            } catch (RuntimeException e) {
                LOG.error("Abandon du webhook {} non signalé", entry.id(), e);
            }
        }
    }
}
