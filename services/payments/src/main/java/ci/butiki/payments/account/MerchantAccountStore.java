package ci.butiki.payments.account;

import ci.butiki.payments.jeko.ComplianceStatus;
import ci.butiki.payments.secrets.EncryptedSecret;
import ci.butiki.payments.secrets.SecretCipher;
import io.swagger.v3.oas.annotations.media.Schema;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

/**
 * Accès aux comptes marchands. Pas de Row-Level Security dans Paiements : chaque requête filtre sur
 * {@code shop_id}, sauf les tâches déclarées (test {@code MerchantAccountStoreTest}).
 *
 * <p>Une inscription enchaîne plusieurs appels à Jèko : {@link #claim} réserve la ligne à un seul traitement, sans
 * garder de transaction ouverte pendant les appels.
 */
@Repository
class MerchantAccountStore {

    static final String EVENT_TYPE = "payments.account.changed";

    static final String INSERT_DRAFT = """
            insert into payments.merchant_accounts
                (shop_id, country, business_name, status, secret_key_version,
                 payout_number_enc, payout_number_hash, payout_number_masked)
            select ?::uuid, ?, ?, 'DRAFT', ?::integer, ?::bytea, ?, ?
            where not exists (select 1 from payments.account_closures where shop_id = ?)
            on conflict (shop_id) do nothing
            """;

    static final String FIND = "select * from payments.merchant_accounts where shop_id = ?";

    static final String CLAIM = """
            update payments.merchant_accounts set version = version + 1, locked_until = ?
            where shop_id = ? and (locked_until is null or locked_until < ?)
            returning *
            """;

    static final String RELEASE = """
            update payments.merchant_accounts set locked_until = null where shop_id = ? and version = ?
            """;

    static final String PREVIOUS = """
            select status, payout_number_hash, payout_number_masked from payments.merchant_accounts
            where shop_id = ? and version = ? for update
            """;

    static final String UPDATE = """
            update payments.merchant_accounts set
                business_name = ?, status = ?, provider_business_id = ?, provider_store_id = ?,
                api_key_id_enc = ?, api_key_enc = ?, webhook_secret_enc = ?, secret_key_version = ?,
                fee_catalog_assigned = ?, kyc_status = ?, compliance_verification_id = ?, payout_contact_id = ?,
                payout_number_enc = ?, payout_number_hash = ?, payout_number_masked = ?,
                kyc_started_at = ?, last_checked_at = ?, next_check_at = ?
            where shop_id = ? and version = ?
            """;

    static final String INSERT_CHANGE = """
            insert into payments.merchant_account_changes
                (shop_id, position, kind, from_value, to_value, actor_account_id)
            select ?, coalesce(max(position), 0) + 1, ?, ?, ?, ?
            from payments.merchant_account_changes where shop_id = ?
            """;

    static final String INSERT_EVENT = """
            insert into payments.outbox_events (shop_id, id, type, version, payload, correlation_id)
            values (?, ?, ?, 1, ?::jsonb, ?)
            """;

    static final String HISTORY = """
            select kind, from_value, to_value, at from payments.merchant_account_changes where shop_id = ?
            order by position
            """;

    /** Tâche transversale : les vérifications d'identité à relire, toutes boutiques confondues. */
    /** Tâche transversale : les boutiques qui ont un magasin chez Jèko, donc un relevé à rapprocher. */
    static final String WITH_STORE = """
            select shop_id from payments.merchant_accounts
            where api_key_enc is not null and provider_store_id is not null
            order by shop_id
            """;

    static final String DUE_FOR_CHECK = """
            select shop_id from payments.merchant_accounts
            where next_check_at <= ? order by next_check_at limit ?
            """;

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final SecretCipher cipher;
    private final Clock clock;
    private final JsonMapper json;

    MerchantAccountStore(
            JdbcTemplate jdbc, TransactionTemplate transactions, SecretCipher cipher, Clock clock, JsonMapper json) {
        this.jdbc = jdbc;
        this.transactions = transactions;
        this.cipher = cipher;
        this.clock = clock;
        this.json = json;
    }

    /** Sans effet si la boutique a déjà une ligne, ou si sa fermeture est demandée. */
    void createDraft(
            UUID shopId,
            String country,
            String businessName,
            EncryptedSecret payoutNumber,
            String payoutNumberHash,
            String payoutNumberMasked) {
        jdbc.update(
                INSERT_DRAFT,
                shopId,
                country,
                businessName,
                payoutNumber.keyVersion(),
                payoutNumber.data(),
                payoutNumberHash,
                payoutNumberMasked,
                shopId);
    }

    Optional<MerchantAccount> find(UUID shopId) {
        return jdbc.query(FIND, this::read, shopId).stream().findFirst();
    }

    /** Journal du compte ; les numéros y sont masqués, et l'auteur d'un changement n'est pas rendu. */
    List<Change> history(UUID shopId) {
        return jdbc.query(
                HISTORY,
                (rs, row) -> new Change(
                        rs.getString("kind"), rs.getString("from_value"), rs.getString("to_value"), instant(rs, "at")),
                shopId);
    }

    @Schema(name = "ExportedPaymentChange")
    record Change(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String kind,

            String from,
            String to,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant at) {}

    /** Réserve la ligne pour la durée {@code lease} ; vide si un autre traitement la tient ou si elle n'existe pas. */
    Optional<MerchantAccount> claim(UUID shopId, Duration lease) {
        Instant now = clock.instant();
        return jdbc.query(CLAIM, this::read, Timestamp.from(now.plus(lease)), shopId, Timestamp.from(now)).stream()
                .findFirst();
    }

    void release(MerchantAccount account) {
        jdbc.update(RELEASE, account.shopId, account.version);
    }

    /**
     * Enregistre le compte réservé. Les changements de statut et de numéro sont journalisés ; un changement du statut
     * publié est écrit dans la boîte d'envoi. Le tout dans la même transaction.
     *
     * @param actor compte à l'origine du changement, ou {@code null} pour le système
     */
    void save(MerchantAccount account, UUID actor) {
        transactions.executeWithoutResult(tx -> {
            Previous previous = jdbc
                    .query(
                            PREVIOUS,
                            (rs, row) -> new Previous(
                                    AccountStatus.valueOf(rs.getString("status")),
                                    rs.getString("payout_number_hash"),
                                    rs.getString("payout_number_masked")),
                            account.shopId,
                            account.version)
                    .stream()
                    .findFirst()
                    .orElseThrow(() -> new IllegalStateException(
                            "Compte de la boutique " + account.shopId + " repris par un autre traitement"));
            write(account);
            if (!previous.payoutNumberHash().equals(account.payoutNumberHash)) {
                logChange(
                        account.shopId,
                        "PAYOUT_NUMBER",
                        previous.payoutNumberMasked(),
                        account.payoutNumberMasked,
                        actor);
            }
            if (previous.status() == account.status) {
                return;
            }
            logChange(account.shopId, "STATUS", previous.status().name(), account.status.name(), actor);
            if (previous.status().published() != account.status.published()) {
                jdbc.update(
                        INSERT_EVENT,
                        account.shopId,
                        UUID.randomUUID(),
                        EVENT_TYPE,
                        json.writeValueAsString(
                                Map.of("status", account.status.published().name())),
                        MDC.get("X-Correlation-Id"));
            }
        });
    }

    private void logChange(UUID shopId, String kind, String from, String to, UUID actor) {
        jdbc.update(INSERT_CHANGE, shopId, kind, from, to, actor, shopId);
    }

    private record Previous(AccountStatus status, String payoutNumberHash, String payoutNumberMasked) {}

    List<UUID> withStore() {
        return jdbc.queryForList(WITH_STORE, UUID.class);
    }

    List<UUID> dueForCheck(int limit) {
        return jdbc.queryForList(DUE_FOR_CHECK, UUID.class, Timestamp.from(clock.instant()), limit);
    }

    private void write(MerchantAccount a) {
        // Toutes les valeurs d'une ligne sont sous la même version de clé : une écriture rechiffre les anciennes.
        EncryptedSecret payoutNumber = current(a.payoutNumber, a.shopId, "payout_number_enc");
        EncryptedSecret apiKeyId = current(a.apiKeyId, a.shopId, "api_key_id_enc");
        EncryptedSecret apiKey = current(a.apiKey, a.shopId, "api_key_enc");
        EncryptedSecret webhookSecret = current(a.webhookSecret, a.shopId, "webhook_secret_enc");
        jdbc.update(
                UPDATE,
                a.businessName,
                a.status.name(),
                a.businessId,
                a.storeId,
                data(apiKeyId),
                data(apiKey),
                data(webhookSecret),
                payoutNumber.keyVersion(),
                a.feeCatalogAssigned,
                a.kycStatus == null ? null : a.kycStatus.name(),
                a.complianceId,
                a.payoutContactId,
                payoutNumber.data(),
                a.payoutNumberHash,
                a.payoutNumberMasked,
                timestamp(a.kycStartedAt),
                timestamp(a.lastCheckedAt),
                timestamp(a.nextCheckAt),
                a.shopId,
                a.version);
    }

    private EncryptedSecret current(EncryptedSecret secret, UUID shopId, String column) {
        if (secret == null || secret.keyVersion() == cipher.activeVersion()) {
            return secret;
        }
        return cipher.encrypt(cipher.decrypt(secret, shopId, column), shopId, column);
    }

    private MerchantAccount read(ResultSet rs, int row) throws SQLException {
        var account = new MerchantAccount(
                rs.getObject("shop_id", UUID.class), rs.getString("country"), rs.getLong("version"));
        int keyVersion = rs.getInt("secret_key_version");
        account.businessName = rs.getString("business_name");
        account.status = AccountStatus.valueOf(rs.getString("status"));
        account.businessId = rs.getString("provider_business_id");
        account.storeId = rs.getString("provider_store_id");
        account.apiKeyId = secret(rs.getBytes("api_key_id_enc"), keyVersion);
        account.apiKey = secret(rs.getBytes("api_key_enc"), keyVersion);
        account.webhookSecret = secret(rs.getBytes("webhook_secret_enc"), keyVersion);
        account.feeCatalogAssigned = rs.getBoolean("fee_catalog_assigned");
        String kyc = rs.getString("kyc_status");
        account.kycStatus = kyc == null ? null : ComplianceStatus.valueOf(kyc);
        account.complianceId = rs.getString("compliance_verification_id");
        account.payoutContactId = rs.getString("payout_contact_id");
        account.payoutsHoldUntil = instant(rs, "payouts_hold_until");
        account.riskHoldUntil = instant(rs, "risk_hold_until");
        account.payoutNumber = secret(rs.getBytes("payout_number_enc"), keyVersion);
        account.payoutNumberHash = rs.getString("payout_number_hash");
        account.payoutNumberMasked = rs.getString("payout_number_masked");
        account.kycStartedAt = instant(rs, "kyc_started_at");
        account.lastCheckedAt = instant(rs, "last_checked_at");
        account.nextCheckAt = instant(rs, "next_check_at");
        return account;
    }

    private static EncryptedSecret secret(byte[] data, int keyVersion) {
        return data == null ? null : new EncryptedSecret(data, keyVersion);
    }

    private static byte[] data(EncryptedSecret secret) {
        return secret == null ? null : secret.data();
    }

    private static Timestamp timestamp(Instant instant) {
        return instant == null ? null : Timestamp.from(instant);
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp value = rs.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }
}
