package ci.butiki.payments.review;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Journal des décisions de l'équipe, en ajout seul, et alerte quand un fait les contredit. */
@Repository
public class TransferReviews {

    private static final Logger LOG = LoggerFactory.getLogger(TransferReviews.class);

    static final String INSERT = """
            insert into payments.transfer_reviews
                (id, kind, shop_id, target_id, decision, observed, reference, provider_transfer_id, reason, actor_id,
                 actor_ip_hash)
            values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;

    /** {@code is not distinct from} : un virement vers Butiki n'a pas de boutique. */
    static final String DECLARED_NOT_SENT = """
            select target_id from payments.transfer_reviews
            where reference = ? and kind = ? and shop_id is not distinct from ?::uuid and decision = 'NOT_SENT'
            limit 1
            """;

    static final String REFERENCES_NOT_SENT = """
            select distinct reference from payments.transfer_reviews
            where kind = ? and target_id = ? and shop_id is not distinct from ?::uuid and decision = 'NOT_SENT'
            order by reference
            """;

    private final JdbcTemplate jdbc;
    private final Map<TransferKind, Counter> contradicted = new EnumMap<>(TransferKind.class);

    TransferReviews(JdbcTemplate jdbc, MeterRegistry registry) {
        this.jdbc = jdbc;
        // Créés à zéro dès le démarrage : sinon Prometheus ne verrait pas la première hausse.
        for (TransferKind kind : TransferKind.values()) {
            contradicted.put(
                    kind,
                    Counter.builder("butiki.payments.reviews.contradicted")
                            .tag("kind", kind.name())
                            .description(
                                    "Transferts déclarés jamais partis, puis annoncés par Jèko alors que l'argent a pu repartir")
                            .register(registry));
        }
    }

    /** Dans la transaction de l'effet : l'un ne s'enregistre jamais sans l'autre. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(TransferReview review) {
        insert(
                review.kind(),
                review.shopId(),
                review.targetId(),
                review.decision().name(),
                review.observed().name(),
                review.reference(),
                review.providerTransferId(),
                review.reason(),
                review.reviewer());
    }

    /** Relance d'un virement vers Butiki, dans la transaction de l'effet. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordRetry(UUID platformPayoutId, String reason, Reviewer reviewer) {
        insert(TransferKind.PLATFORM_PAYOUT, null, platformPayoutId, "RETRY", null, null, null, reason, reviewer);
    }

    /** Le transfert de cette référence, si l'équipe l'a déclaré jamais parti. */
    public Optional<UUID> declaredNotSent(TransferKind kind, UUID shopId, String reference) {
        if (reference == null || reference.isBlank()) {
            return Optional.empty();
        }
        return jdbc.queryForList(DECLARED_NOT_SENT, UUID.class, reference, kind.name(), shopId).stream()
                .findFirst();
    }

    /**
     * Les essais de ce transfert que l'équipe a déclarés jamais partis. À relire avant tout nouvel envoi : le constat
     * date du moment de la décision, et leur webhook peut ne jamais arriver.
     */
    public List<String> referencesDeclaredNotSent(TransferKind kind, UUID shopId, UUID targetId) {
        return jdbc.queryForList(REFERENCES_NOT_SENT, String.class, kind.name(), targetId, shopId);
    }

    /** Un transfert déclaré jamais parti a réussi, trop tard pour retenir le suivant : double paiement probable. */
    public void contradicted(TransferKind kind, UUID targetId, String reference) {
        LOG.error(
                "Double paiement probable : le transfert {} ({} {}), déclaré jamais parti, a réussi chez Jèko",
                reference,
                kind,
                targetId);
        contradicted.get(kind).increment();
    }

    /** Un transfert déclaré jamais parti est annoncé par Jèko, mais son résultat n'a jamais pu être lu. */
    void unreadable(TransferKind kind, UUID targetId, String reference) {
        LOG.error(
                "Double paiement possible : le transfert {} ({} {}), déclaré jamais parti, est annoncé par Jèko mais reste"
                        + " illisible",
                reference,
                kind,
                targetId);
        contradicted.get(kind).increment();
    }

    private void insert(
            TransferKind kind,
            UUID shopId,
            UUID targetId,
            String decision,
            String observed,
            String reference,
            String providerTransferId,
            String reason,
            Reviewer reviewer) {
        jdbc.update(
                INSERT,
                UUID.randomUUID(),
                kind.name(),
                shopId,
                targetId,
                decision,
                observed,
                reference,
                providerTransferId,
                reason,
                reviewer.id(),
                reviewer.ipHash());
    }
}
