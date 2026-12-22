package ci.butiki.payments.risk;

import ci.butiki.payments.secrets.EncryptedSecret;
import ci.butiki.payments.secrets.SecretCipher;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Écrit l'observation d'un événement, évalue les règles et met à jour les dossiers. Appelé dans la transaction du
 * consommateur : tout ou rien, avec la marque de dédoublonnage. Aucune donnée personnelle dans les journaux.
 */
class RiskEngine {

    private static final Logger LOG = LoggerFactory.getLogger(RiskEngine.class);

    private final RiskStore store;
    private final RiskRules rules;
    private final RiskProperties props;
    private final RiskHashes hashes;
    private final SecretCipher cipher;
    private final RiskMetrics metrics;
    private final Clock clock;

    RiskEngine(
            RiskStore store,
            RiskRules rules,
            RiskProperties props,
            RiskHashes hashes,
            SecretCipher cipher,
            RiskMetrics metrics,
            Clock clock) {
        this.store = store;
        this.rules = rules;
        this.props = props;
        this.hashes = hashes;
        this.cipher = cipher;
        this.metrics = metrics;
        this.clock = clock;
    }

    void handle(RiskEvent received) {
        RiskEvent e = received.kind() == RiskEvent.Kind.ORDER_CREATED ? received : withOrderFacts(received);
        String payer = payerHash(e);
        if (!store.insertObservation(e, payer)) {
            return;
        }
        apply(e.shopId(), rules.evaluate(e, payer), e.occurredAt());
    }

    /** Écrit les signaux, puis recalcule le score et le dossier de chaque sujet touché. */
    void apply(UUID shopId, List<RiskHit> hits, Instant at) {
        for (RiskHit hit : hits) {
            store.upsertSignal(shopId, hit, at);
            metrics.hit(hit.rule());
        }
        hits.stream()
                .map(h -> Map.entry(h.subjectType(), h.subjectId()))
                .distinct()
                .forEach(subject -> refreshCase(shopId, subject.getKey(), subject.getValue(), at));
    }

    private void refreshCase(UUID shopId, SubjectType type, UUID subjectId, Instant at) {
        int score = store.score(shopId, subjectId, at.minus(props.scoreWindow()));
        RiskLevel level = props.level(score);
        if (level == RiskLevel.NONE) {
            return;
        }
        // Observation : le dossier dit seulement ce qui se serait passé, rien n'est retenu ni envoyé.
        boolean wouldHold = props.shadow() && level == RiskLevel.REVIEW;
        store.upsertCase(shopId, type, subjectId, score, level, props.shadow(), wouldHold);
        if (props.shadow() || level == RiskLevel.LOG) {
            return;
        }
        RiskStore.CaseState state = store.caseState(shopId, type, subjectId).orElseThrow();
        // Une retenue levée par un administrateur ne se repose pas : hold_until reste la trace de la première.
        if (level == RiskLevel.REVIEW && props.autoHold().enabled() && state.holdUntil() == null) {
            Instant until = clock.instant().plus(props.autoHold().duration());
            store.placeHold(shopId, state.id(), until);
            metrics.hold();
            LOG.warn("Dossier de risque {} {} : reversements retenus jusqu'à {}", type, subjectId, until);
        }
        if (state.flaggedLevel() == null || state.flaggedLevel().compareTo(level) < 0) {
            Instant effective = store.activeHold(shopId, clock.instant()).orElse(null);
            alert(shopId, state.id(), type, subjectId, score, level, effective);
            LOG.warn("Dossier de risque {} {} : score {}, palier {}", type, subjectId, score, level);
        }
    }

    /** Une alerte par dossier et par palier atteint, publiée dans la transaction du consommateur. */
    private void alert(
            UUID shopId, UUID caseId, SubjectType type, UUID subjectId, int score, RiskLevel level, Instant holdUntil) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("caseId", caseId.toString());
        data.put("level", level.name());
        data.put("subjectType", type.name());
        if (type == SubjectType.ORDER) {
            data.put("orderId", subjectId.toString());
        }
        data.put("score", score);
        data.put("rules", store.ruleCodes(shopId, subjectId));
        data.put("held", holdUntil != null);
        if (holdUntil != null) {
            data.put("holdUntil", holdUntil.toString());
        }
        store.publishFlagged(shopId, data);
        store.markFlagged(shopId, caseId, level);
        metrics.flagged(level);
    }

    /** Reprend de la commande ce que l'événement ne porte pas : numéro, nom, adresse, mode de paiement. */
    private RiskEvent withOrderFacts(RiskEvent e) {
        return store.orderFacts(e.shopId(), e.orderId())
                .map(f -> new RiskEvent(
                        e.id(),
                        e.kind(),
                        e.shopId(),
                        e.occurredAt(),
                        e.orderId(),
                        e.paymentId(),
                        f.phoneHash(),
                        f.nameHash(),
                        f.ipHash(),
                        f.paymentMethod(),
                        e.reason(),
                        e.amount() != null ? e.amount() : f.amount(),
                        e.currency()))
                .orElse(e);
    }

    /**
     * Empreinte du numéro du payeur, au même format que celle de la commande : le numéro chiffré est lu puis réduit à
     * ses chiffres, sans jamais être gardé ni journalisé ; s'il a été effacé, l'empreinte déjà enregistrée sert.
     */
    private String payerHash(RiskEvent e) {
        boolean paid = e.kind() == RiskEvent.Kind.PAYMENT_CONFIRMED || e.kind() == RiskEvent.Kind.ORDER_REFUNDED;
        if (!paid || e.paymentId() == null) {
            return null;
        }
        return store.payerNumber(e.shopId(), e.paymentId())
                .map(p -> {
                    if (p.encrypted() != null) {
                        try {
                            return hashes.phone(cipher.decrypt(
                                    new EncryptedSecret(p.encrypted(), p.keyVersion()),
                                    e.shopId(),
                                    "payer_number_enc"));
                        } catch (IllegalStateException ex) {
                            LOG.warn(
                                    "Numéro du payeur du paiement {} illisible : empreinte enregistrée utilisée",
                                    e.paymentId());
                        }
                    }
                    return p.hash();
                })
                .orElse(null);
    }
}
