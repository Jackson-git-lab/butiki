package ci.butiki.payments.account;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

/**
 * Fermetures de compte. Comme {@link MerchantAccountStore}, chaque requête filtre sur {@code shop_id}, sauf les tâches
 * déclarées (test {@code AccountClosureStoreTest}).
 */
@Repository
class AccountClosureStore {

    static final String CLOSED_EVENT = "payments.account.closed";

    static final String REQUEST = """
            insert into payments.account_closures (shop_id, requested_at, next_attempt_at) values (?, ?, ?)
            on conflict (shop_id) do nothing
            """;

    static final String REQUESTED = """
            select count(*) from payments.account_closures where shop_id = ?
            """;

    static final String COMPLETED_AT = """
            select completed_at from payments.account_closures where shop_id = ? and completed_at is not null
            """;

    static final String COMPLETE = """
            update payments.account_closures set completed_at = ? where shop_id = ? and completed_at is null
            """;

    /** Une fermeture déjà confirmée reste : le compte effacé ne revient pas. */
    static final String CANCEL_PENDING = """
            delete from payments.account_closures where shop_id = ? and completed_at is null
            """;

    static final String LOCK_PENDING = """
            select shop_id from payments.account_closures where shop_id = ? and completed_at is null for update
            """;

    /** Tâche transversale : les fermetures à faire avancer, toutes boutiques confondues. */
    static final String CLAIM_DUE = """
            update payments.account_closures set next_attempt_at = ?
            where shop_id in (
                select shop_id from payments.account_closures
                where completed_at is null and next_attempt_at <= ?
                order by next_attempt_at limit ?
                for update skip locked)
            returning shop_id
            """;

    /**
     * L'argent d'une commande qui n'est pas encore arrivé à destination, lu en une seule fois pour ne pas le manquer
     * entre deux lectures. Un paiement encaissé n'est soldé que reversé ou remboursé. Un remboursement bloqué dont rien
     * n'est parti ne retient pas la fermeture seulement si le prix de ce même paiement a été reversé : le motif du
     * blocage ne suffit pas, un reversement « peut-être parti » a pu être annulé ensuite, ou porter sur un autre
     * paiement de la commande.
     */
    static final String PENDING_MONEY = """
            select
                exists (select 1 from payments.payments p
                        where p.shop_id = ? and p.purpose = 'ORDER'
                          and (p.status in ('CREATED', 'REQUESTED') or p.next_check_at is not null)) as open_payment,
                exists (select 1 from payments.payments p
                        where p.shop_id = ? and p.purpose = 'ORDER' and p.status in ('SUCCEEDED', 'AMOUNT_MISMATCH')
                          and not exists (select 1 from payments.payouts o
                                          where o.shop_id = p.shop_id and o.payment_id = p.id and o.status = 'PAID_OUT')
                          and not exists (select 1 from payments.refunds r
                                          where r.shop_id = p.shop_id and r.payment_id = p.id
                                            and r.status in ('COMPLETED', 'DECLARED'))) as unsettled_payment,
                exists (select 1 from payments.payouts o
                        where o.shop_id = ? and o.status not in ('PAID_OUT', 'CANCELLED')) as payout,
                exists (select 1 from payments.refunds r
                        where r.shop_id = ? and r.status not in ('COMPLETED', 'DECLARED')
                          and not (r.status = 'BLOCKED' and r.reference is null and not r.maybe_sent
                              and r.blocked_reason in ('PAYOUT_ALREADY_SENT', 'PAYER_NUMBER_UNAVAILABLE')
                              and exists (select 1 from payments.payouts o
                                          where o.shop_id = r.shop_id and o.payment_id = r.payment_id
                                            and o.status = 'PAID_OUT'))) as refund
            """;

    static final String LOCK_ACCOUNT = """
            select status from payments.merchant_accounts where shop_id = ? and version = ? for update
            """;

    static final String ERASE_ACCOUNT = """
            update payments.merchant_accounts set
                status = 'CLOSED', closed_at = ?, api_key_id_enc = null, api_key_enc = null, webhook_secret_enc = null,
                payout_number_enc = null, payout_contact_id = null, payouts_hold_until = null, next_check_at = null,
                locked_until = null
            where shop_id = ? and version = ?
            """;

    static final String ERASE_NUMBER_CHANGES = """
            update payments.payout_number_changes set
                status = case when status = 'APPLIED' then status else 'CANCELLED' end, new_number_enc = null
            where shop_id = ?
            """;

    /** Tâche transversale : les empreintes des comptes fermés arrivées au terme de leur conservation. */
    static final String PURGE_NUMBER_CHANGES = """
            update payments.payout_number_changes c set new_number_hash = null, new_number_masked = null
            where c.new_number_hash is not null
              and exists (select 1 from payments.merchant_accounts a
                          where a.shop_id = c.shop_id and a.status = 'CLOSED' and a.closed_at < ?)
            """;

    /** Tâche transversale, comme la précédente. */
    static final String PURGE_ACCOUNTS = """
            update payments.merchant_accounts set payout_number_hash = null, payout_number_masked = null
            where status = 'CLOSED' and closed_at < ? and payout_number_hash is not null
            """;

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final Clock clock;
    private final JsonMapper json;

    AccountClosureStore(JdbcTemplate jdbc, TransactionTemplate transactions, Clock clock, JsonMapper json) {
        this.jdbc = jdbc;
        this.transactions = transactions;
        this.clock = clock;
        this.json = json;
    }

    /** Ce qui retient la fermeture. */
    record Pending(boolean openPayment, boolean unsettledPayment, boolean payout, boolean refund) {

        boolean none() {
            return !openPayment && !unsettledPayment && !payout && !refund;
        }
    }

    /**
     * Enregistre la demande, à traiter tout de suite. Redemandée alors que le compte est déjà fermé, la confirmation
     * est publiée de nouveau : Commerce redemande tant qu'il ne l'a pas reçue.
     */
    void request(UUID shopId) {
        transactions.executeWithoutResult(tx -> {
            Timestamp now = Timestamp.from(clock.instant());
            if (jdbc.update(REQUEST, shopId, now, now) == 1) {
                return;
            }
            jdbc.queryForList(COMPLETED_AT, Timestamp.class, shopId)
                    .forEach(completed -> publishClosed(shopId, completed.toInstant()));
        });
    }

    /** La boutique a rouvert : la fermeture pas encore faite est abandonnée. */
    void cancel(UUID shopId) {
        jdbc.update(CANCEL_PENDING, shopId);
    }

    boolean requested(UUID shopId) {
        return jdbc.queryForObject(REQUESTED, Integer.class, shopId) > 0;
    }

    /** Réserve les fermetures dues : elles ne reviennent qu'après {@code retryDelay}. */
    List<UUID> claimDue(Duration retryDelay, int limit) {
        Instant now = clock.instant();
        return jdbc.queryForList(
                CLAIM_DUE, UUID.class, Timestamp.from(now.plus(retryDelay)), Timestamp.from(now), limit);
    }

    Pending pending(UUID shopId) {
        return jdbc.queryForObject(
                PENDING_MONEY,
                (rs, row) -> new Pending(
                        rs.getBoolean("open_payment"),
                        rs.getBoolean("unsettled_payment"),
                        rs.getBoolean("payout"),
                        rs.getBoolean("refund")),
                shopId,
                shopId,
                shopId,
                shopId);
    }

    /** La boutique n'a pas de compte : rien à effacer, seulement à confirmer. */
    void completeWithoutAccount(UUID shopId) {
        transactions.executeWithoutResult(tx -> complete(shopId, clock.instant()));
    }

    /**
     * Efface les clés et le numéro du compte réservé, et publie la confirmation, ensemble ou pas du tout.
     *
     * @return faux si rien n'a été effacé : un mouvement d'argent est apparu, le compte a été repris, ou la boutique a
     *     rouvert
     */
    boolean close(MerchantAccount account) {
        return Boolean.TRUE.equals(transactions.execute(tx -> {
            var previous = jdbc.queryForList(LOCK_ACCOUNT, String.class, account.shopId, account.version);
            if (previous.isEmpty()
                    || jdbc.queryForList(LOCK_PENDING, UUID.class, account.shopId)
                            .isEmpty()
                    || !pending(account.shopId).none()) {
                return false;
            }
            AccountStatus status = AccountStatus.valueOf(previous.getFirst());
            Instant now = clock.instant();
            jdbc.update(ERASE_ACCOUNT, Timestamp.from(now), account.shopId, account.version);
            jdbc.update(ERASE_NUMBER_CHANGES, account.shopId);
            jdbc.update(
                    MerchantAccountStore.INSERT_CHANGE,
                    account.shopId,
                    "STATUS",
                    status.name(),
                    AccountStatus.CLOSED.name(),
                    null,
                    account.shopId);
            if (status.published() != AccountStatus.CLOSED.published()) {
                publish(
                        account.shopId,
                        MerchantAccountStore.EVENT_TYPE,
                        Map.of("status", AccountStatus.CLOSED.published().name()));
            }
            complete(account.shopId, now);
            return true;
        }));
    }

    /** Efface les empreintes des comptes fermés avant {@code before}. */
    void purgeFingerprints(Instant before) {
        transactions.executeWithoutResult(tx -> {
            jdbc.update(PURGE_NUMBER_CHANGES, Timestamp.from(before));
            jdbc.update(PURGE_ACCOUNTS, Timestamp.from(before));
        });
    }

    private void complete(UUID shopId, Instant at) {
        if (jdbc.update(COMPLETE, Timestamp.from(at), shopId) == 1) {
            publishClosed(shopId, at);
        }
    }

    private void publishClosed(UUID shopId, Instant closedAt) {
        publish(shopId, CLOSED_EVENT, Map.of("closedAt", closedAt.toString()));
    }

    private void publish(UUID shopId, String type, Map<String, String> data) {
        jdbc.update(
                MerchantAccountStore.INSERT_EVENT,
                shopId,
                UUID.randomUUID(),
                type,
                json.writeValueAsString(data),
                MDC.get("X-Correlation-Id"));
    }
}
