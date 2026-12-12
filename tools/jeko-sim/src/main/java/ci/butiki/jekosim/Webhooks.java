package ci.butiki.jekosim;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Envoi des webhooks : corps signé, trois essais sur erreur serveur, 429 ou délai dépassé. */
@Component
class Webhooks {

    private static final Logger LOG = LoggerFactory.getLogger(Webhooks.class);

    private final SimState state;
    private final SimProperties properties;
    private final Faults faults;
    private final JsonMapper mapper;
    private final HttpClient client;
    private final List<Delivery> deliveries = new CopyOnWriteArrayList<>();
    private Message held;

    Webhooks(SimState state, SimProperties properties, Faults faults, JsonMapper mapper) {
        this.state = state;
        this.properties = properties;
        this.faults = faults;
        this.mapper = mapper;
        this.client = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(properties.webhook().timeout())
                .build();
    }

    /** Une livraison terminée ou en cours ; {@code statuses} : réponse de chaque essai, 0 si aucune. */
    record Delivery(String event, String body, String signature, List<Integer> statuses) {}

    private record Message(URI url, String event, byte[] body, String signature) {}

    /** Sans abonnement, le marchand ne reçoit rien ; sinon le corps est signé avec son secret. */
    synchronized void publish(String businessId, String event, Object payload) {
        SimState.Subscription subscription;
        synchronized (state) {
            subscription = state.subscriptions.get(businessId);
        }
        if (subscription == null) {
            return;
        }
        URI url = target(subscription.url());
        byte[] body = mapper.writeValueAsBytes(payload);
        var message = new Message(url, event, body, sign(body, subscription.secret()));
        if (faults.take(Faults.Type.WEBHOOK_LOST).isPresent()) {
            return;
        }
        if (faults.take(Faults.Type.WEBHOOK_BAD_SIGNATURE).isPresent()) {
            message = new Message(url, event, body, sign(body, subscription.secret() + "-faux"));
        }
        // Désordre : ce message attend le suivant et part après lui.
        if (faults.take(Faults.Type.WEBHOOK_OUT_OF_ORDER).isPresent() && held == null) {
            held = message;
            return;
        }
        var queue = new ArrayList<Message>();
        queue.add(message);
        if (faults.take(Faults.Type.WEBHOOK_DUPLICATE).isPresent()) {
            queue.add(message);
        }
        if (held != null) {
            queue.add(held);
            held = null;
        }
        send(queue, 0);
    }

    /**
     * L'abonnement exige HTTPS, comme chez Jèko. En développement, {@code jeko-sim.webhook.url} remplace son hôte
     * (et son protocole) par celui d'un service local ; le chemin est gardé.
     */
    private URI target(String subscribed) {
        String override = properties.webhook().url();
        if (override == null || override.isBlank()) {
            return URI.create(subscribed);
        }
        return URI.create(override).resolve(URI.create(subscribed).getRawPath());
    }

    List<Delivery> deliveries() {
        return deliveries;
    }

    synchronized void reset() {
        held = null;
        deliveries.clear();
    }

    static String sign(byte[] body, String secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(body));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Les messages d'une file partent l'un après l'autre, pour garder l'ordre voulu. */
    private void send(List<Message> queue, int index) {
        if (index >= queue.size()) {
            return;
        }
        Message message = queue.get(index);
        var delivery = new Delivery(
                message.event(),
                new String(message.body(), StandardCharsets.UTF_8),
                message.signature(),
                new CopyOnWriteArrayList<>());
        deliveries.add(delivery);
        attempt(message, delivery, 0, () -> send(queue, index + 1));
    }

    private void attempt(Message message, Delivery delivery, int number, Runnable next) {
        Duration timeout = properties.webhook().timeout();
        var request = HttpRequest.newBuilder(message.url())
                .timeout(timeout)
                .header("Content-Type", "application/json")
                .header("Jeko-Signature", message.signature())
                .header("Jeko-Event", message.event())
                .header("Jeko-Webhook-Version", "1")
                .POST(HttpRequest.BodyPublishers.ofByteArray(message.body()))
                .build();
        client.sendAsync(request, HttpResponse.BodyHandlers.discarding()).whenComplete((response, error) -> {
            int status = error == null ? response.statusCode() : 0;
            delivery.statuses().add(status);
            boolean retry = status == 0 || status == 429 || status >= 500;
            var delays = properties.webhook().retryDelays();
            if (retry && number < delays.size()) {
                Executor after =
                        CompletableFuture.delayedExecutor(delays.get(number).toMillis(), TimeUnit.MILLISECONDS);
                after.execute(() -> attempt(message, delivery, number + 1, next));
                return;
            }
            if (status / 100 != 2) {
                LOG.warn("Webhook {} non livré (statut {})", message.event(), status);
            }
            next.run();
        });
    }
}
