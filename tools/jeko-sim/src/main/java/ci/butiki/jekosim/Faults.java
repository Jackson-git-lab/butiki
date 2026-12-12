package ci.butiki.jekosim;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import org.springframework.stereotype.Component;

/** Pannes commandées par {@code POST /sim/faults} : chacune sert {@code count} fois, puis disparaît. */
@Component
class Faults {

    enum Type {
        // Sur les appels à l'API
        LATENCY,
        SERVER_ERROR,
        RATE_LIMIT,
        CUT,
        // Sur les webhooks
        WEBHOOK_LOST,
        WEBHOOK_DUPLICATE,
        WEBHOOK_OUT_OF_ORDER,
        WEBHOOK_BAD_SIGNATURE,
        // Sur les opérations
        TRANSFER_COMPLIANCE_REQUIRED,
        TRANSFER_INVALID_NUMBER,
        TRANSFER_ERROR,
        AMOUNT_MISMATCH,
        PAYMENT_DELAYED
    }

    /**
     * @param path fragment de chemin visé (pannes d'appel), toutes les routes sinon
     * @param processed la requête est traitée avant la panne ; par défaut oui pour une coupure (réponse perdue),
     *     non pour une erreur 500
     * @param durationSeconds durée du blocage 429, 10 minutes par défaut
     * @param delaySeconds retard d'un paiement
     * @param amountCents montant réellement payé ; montant demandé + 1 F par défaut
     */
    record Fault(
            Type type,
            Integer count,
            String path,
            Boolean processed,
            Long delayMs,
            Long durationSeconds,
            Long delaySeconds,
            Long amountCents) {}

    private static final class Active {
        private final Fault fault;
        private int remaining;

        private Active(Fault fault) {
            this.fault = fault;
            this.remaining = fault.count() == null ? 1 : fault.count();
        }
    }

    private final List<Active> active = new ArrayList<>();
    private Instant blockedUntil = Instant.EPOCH;

    synchronized void add(Fault fault) {
        Check.present(fault.type(), "type");
        if (fault.type() == Type.RATE_LIMIT) {
            long seconds = fault.durationSeconds() == null ? 600 : fault.durationSeconds();
            blockedUntil = Instant.now().plusSeconds(seconds);
            return;
        }
        if (fault.type() == Type.LATENCY) {
            Check.present(fault.delayMs(), "delayMs");
        }
        if (fault.type() == Type.PAYMENT_DELAYED) {
            Check.present(fault.delaySeconds(), "delaySeconds");
        }
        active.add(new Active(fault));
    }

    synchronized Optional<Fault> take(Type type) {
        return take(fault -> fault.type() == type);
    }

    /** Panne d'appel à appliquer à ce chemin. */
    synchronized Optional<Fault> takeForCall(String path) {
        return take(
                fault -> (fault.type() == Type.LATENCY || fault.type() == Type.SERVER_ERROR || fault.type() == Type.CUT)
                        && (fault.path() == null || path.contains(fault.path())));
    }

    synchronized boolean rateLimited() {
        return Instant.now().isBefore(blockedUntil);
    }

    synchronized List<Fault> pending() {
        return active.stream().map(a -> a.fault).toList();
    }

    synchronized void reset() {
        active.clear();
        blockedUntil = Instant.EPOCH;
    }

    private Optional<Fault> take(Predicate<Fault> matches) {
        var iterator = active.iterator();
        while (iterator.hasNext()) {
            var candidate = iterator.next();
            if (matches.test(candidate.fault)) {
                if (--candidate.remaining <= 0) {
                    iterator.remove();
                }
                return Optional.of(candidate.fault);
            }
        }
        return Optional.empty();
    }
}
