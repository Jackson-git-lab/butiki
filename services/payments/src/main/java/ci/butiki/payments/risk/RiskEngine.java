package ci.butiki.payments.risk;

import ci.butiki.payments.secrets.EncryptedSecret;
import ci.butiki.payments.secrets.SecretCipher;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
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

    RiskEngine(
            RiskStore store,
            RiskRules rules,
            RiskProperties props,
            RiskHashes hashes,
            SecretCipher cipher,
            RiskMetrics metrics) {
        this.store = store;
        this.rules = rules;
        this.props = props;
        this.hashes = hashes;
        this.cipher = cipher;
        this.metrics = metrics;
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
        Optional<RiskLevel> before = store.caseLevel(shopId, type, subjectId);
        store.upsertCase(shopId, type, subjectId, score, level, props.shadow());
        if (!props.shadow() && before.map(b -> b.compareTo(level) < 0).orElse(true) && level != RiskLevel.LOG) {
            // Pas d'alerte ni de retenue dans cette version : le palier atteint est seulement tracé, sans donnée
            // personnelle.
            LOG.warn("Dossier de risque {} {} : score {}, palier {}", type, subjectId, score, level);
        }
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
