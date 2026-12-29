package ci.butiki.payments.account;

import ci.butiki.payments.account.PayoutNumberChange.Status;
import ci.butiki.payments.secrets.EncryptedSecret;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Accès aux changements de numéro et à la retenue des reversements. {@code payouts_hold_until} n'est renseignée que
 * pendant qu'un changement confirmé attend : l'application et l'annulation la remettent à vide.
 */
@Repository
class PayoutNumberStore {

    static final String FIND_OPEN = """
            select * from payments.payout_number_changes
            where shop_id = ? and status in ('AWAITING_CODE', 'CONFIRMED')
            """;

    static final String LAST_CONFIRMED = """
            select max(confirmed_at) from payments.payout_number_changes
            where shop_id = ? and (status in ('CONFIRMED', 'APPLIED') or cancelled_by_link)
            """;

    static final String AWAITING_APPLICATION = """
            select count(*) from payments.payout_number_changes
            where shop_id = ? and status = 'CONFIRMED'
            """;

    static final String DROP_AWAITING = """
            update payments.payout_number_changes set status = 'CANCELLED'
            where shop_id = ? and status = 'AWAITING_CODE'
            """;

    static final String INSERT = """
            insert into payments.payout_number_changes
                (shop_id, id, new_number_enc, secret_key_version, new_number_hash, new_number_masked, status,
                 actor_account_id)
            values (?, ?, ?, ?, ?, ?, 'AWAITING_CODE', ?)
            """;

    /** Attend une fermeture en cours d'écriture : aucune demande n'est ajoutée à un compte fermé. */
    static final String LOCK_OPEN_ACCOUNT = """
            select status from payments.merchant_accounts where shop_id = ? and status <> 'CLOSED' for share
            """;

    static final String CONFIRM = """
            update payments.payout_number_changes
            set status = 'CONFIRMED', confirmed_at = ?, effective_at = ?, cancel_token_hash = ?
            where shop_id = ? and id = ? and status = 'AWAITING_CODE'
            """;

    static final String CANCEL = """
            update payments.payout_number_changes set status = 'CANCELLED', cancelled_by_link = ?
            where shop_id = ? and id = ? and status = 'CONFIRMED'
            """;

    static final String APPLY = """
            update payments.payout_number_changes set status = 'APPLIED'
            where shop_id = ? and id = ? and status = 'CONFIRMED'
            """;

    static final String CANCELLED_BY_TOKEN = """
            select count(*) from payments.payout_number_changes
            where shop_id = ? and cancel_token_hash = ? and status = 'CANCELLED'
            """;

    static final String HOLD = """
            update payments.merchant_accounts set payouts_hold_until = ? where shop_id = ?
            """;

    /** Tâche transversale : les changements dont la retenue est finie, toutes boutiques confondues. */
    static final String DUE = """
            select shop_id from payments.payout_number_changes
            where status = 'CONFIRMED' and effective_at <= ? order by effective_at limit ?
            """;

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final Clock clock;

    PayoutNumberStore(JdbcTemplate jdbc, TransactionTemplate transactions, Clock clock) {
        this.jdbc = jdbc;
        this.transactions = transactions;
        this.clock = clock;
    }

    /** La demande en attente de code, ou le changement confirmé qui attend la fin de la retenue. */
    Optional<PayoutNumberChange> findOpen(UUID shopId) {
        return jdbc.query(FIND_OPEN, PayoutNumberStore::read, shopId).stream().findFirst();
    }

    /** Vrai tant qu'un changement confirmé n'est pas encore appliqué chez Jèko. */
    boolean awaitsApplication(UUID shopId) {
        return jdbc.queryForObject(AWAITING_APPLICATION, Integer.class, shopId) > 0;
    }

    /**
     * Date du dernier changement qui compte dans la limite : confirmé, ou annulé par le lien (le compte est
     * peut-être aux mains d'un autre). Une annulation par le propriétaire connecté ne compte pas.
     */
    Optional<Instant> lastConfirmed(UUID shopId) {
        Timestamp last = jdbc.queryForObject(LAST_CONFIRMED, Timestamp.class, shopId);
        return Optional.ofNullable(last).map(Timestamp::toInstant);
    }

    /** Remplace une demande dont le code n'a pas été saisi. */
    void request(UUID shopId, EncryptedSecret number, String hash, String masked, UUID actor) {
        transactions.executeWithoutResult(tx -> {
            // Le compte d'abord, comme la fermeture : l'ordre inverse les bloquerait l'une l'autre.
            if (jdbc.queryForList(LOCK_OPEN_ACCOUNT, String.class, shopId).isEmpty()) {
                return;
            }
            jdbc.update(DROP_AWAITING, shopId);
            jdbc.update(INSERT, shopId, UUID.randomUUID(), number.data(), number.keyVersion(), hash, masked, actor);
        });
    }

    /** Confirme et retient les reversements ; faux si la demande n'attendait plus de code. */
    boolean confirm(PayoutNumberChange change, String previousMasked, Instant effectiveAt, String cancelTokenHash) {
        return transactions.execute(tx -> {
            int updated = jdbc.update(
                    CONFIRM,
                    Timestamp.from(clock.instant()),
                    Timestamp.from(effectiveAt),
                    cancelTokenHash,
                    change.shopId(),
                    change.id());
            if (updated == 0) {
                return false;
            }
            jdbc.update(HOLD, Timestamp.from(effectiveAt), change.shopId());
            log(change, "PAYOUT_NUMBER_REQUESTED", previousMasked, change.actor());
            return true;
        });
    }

    /**
     * Annule un changement confirmé et lève la retenue ; faux s'il ne l'était plus.
     *
     * @param actor {@code null} pour une annulation par le lien, sans connexion
     */
    boolean cancel(PayoutNumberChange change, String currentMasked, UUID actor) {
        return transactions.execute(tx -> {
            if (jdbc.update(CANCEL, actor == null, change.shopId(), change.id()) == 0) {
                return false;
            }
            jdbc.update(HOLD, null, change.shopId());
            log(change, "PAYOUT_NUMBER_CANCELLED", currentMasked, actor);
            return true;
        });
    }

    /** Marque le changement appliqué et exécute l'écriture du compte, ensemble ; sans effet s'il a été annulé. */
    void apply(PayoutNumberChange change, Runnable saveAccount) {
        transactions.executeWithoutResult(tx -> {
            if (jdbc.update(APPLY, change.shopId(), change.id()) == 0) {
                return;
            }
            saveAccount.run();
            jdbc.update(HOLD, null, change.shopId());
        });
    }

    boolean cancelledBy(UUID shopId, String cancelTokenHash) {
        return jdbc.queryForObject(CANCELLED_BY_TOKEN, Integer.class, shopId, cancelTokenHash) > 0;
    }

    List<UUID> due(int limit) {
        return jdbc.queryForList(DUE, UUID.class, Timestamp.from(clock.instant()), limit);
    }

    private void log(PayoutNumberChange change, String kind, String currentMasked, UUID actor) {
        jdbc.update(
                MerchantAccountStore.INSERT_CHANGE,
                change.shopId(),
                kind,
                currentMasked,
                change.newNumberMasked(),
                actor,
                change.shopId());
    }

    private static PayoutNumberChange read(ResultSet rs, int row) throws SQLException {
        Timestamp effectiveAt = rs.getTimestamp("effective_at");
        return new PayoutNumberChange(
                rs.getObject("shop_id", UUID.class),
                rs.getObject("id", UUID.class),
                new EncryptedSecret(rs.getBytes("new_number_enc"), rs.getInt("secret_key_version")),
                rs.getString("new_number_hash"),
                rs.getString("new_number_masked"),
                Status.valueOf(rs.getString("status")),
                rs.getObject("actor_account_id", UUID.class),
                effectiveAt == null ? null : effectiveAt.toInstant(),
                rs.getString("cancel_token_hash"));
    }
}
