package ci.butiki.notifications.dispatch;

import ci.butiki.notifications.Channel;
import ci.butiki.notifications.RecipientHasher;
import ci.butiki.notifications.UuidV7;
import ci.butiki.observability.Masking;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Table {@code outgoing_messages}. Toutes les écritures sont des instructions seules : le répartiteur n'ouvre pas de
 * transaction autour de l'envoi. À l'état final (envoyé, échoué, ignoré), le destinataire, l'adresse de repli et les
 * variables sont effacés ; l'empreinte et le repère masqué restent.
 */
public class OutgoingMessageStore {

    private static final int ERROR_LENGTH = 200;
    private static final TypeReference<Map<String, String>> VARIABLES = new TypeReference<>() {};

    private static final String ERASE = "recipient = NULL, fallback_email = NULL, variables = NULL, lease_until = NULL";

    private final JdbcTemplate jdbc;
    private final JsonMapper json;
    private final RecipientHasher hasher;

    public OutgoingMessageStore(JdbcTemplate jdbc, JsonMapper json, RecipientHasher hasher) {
        this.jdbc = jdbc;
        this.json = json;
        this.hasher = hasher;
    }

    /** Met le message en file. @return faux si la même demande (événement, gabarit, rôle) existe déjà */
    public boolean enqueue(NewMessage message, Instant now) {
        return jdbc.update(
                        """
                        INSERT INTO notifications.outgoing_messages
                            (shop_id, id, source_event_id, template, recipient_role, locale, channel, priority,
                             recipient, recipient_hash, recipient_hint, fallback_email, variables,
                             next_attempt_at, expires_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?, ?)
                        ON CONFLICT (shop_id, source_event_id, template, recipient_role) DO NOTHING
                        """,
                        message.shopId(),
                        UuidV7.next(),
                        message.sourceEventId(),
                        message.template(),
                        message.recipientRole(),
                        message.locale(),
                        message.channel().name(),
                        message.priority(),
                        message.recipient(),
                        hasher.hash(message.recipient()),
                        hasher.hint(message.recipient()),
                        message.fallbackEmail(),
                        json.writeValueAsString(message.variables()),
                        ts(now),
                        ts(message.expiresAt()))
                == 1;
    }

    /**
     * Réserve un lot de messages dus : ceux qui attendent et ceux dont le bail a expiré (répartiteur planté). Les lots
     * de deux répartiteurs ne se recouvrent pas ({@code FOR UPDATE SKIP LOCKED}). Ordre : priorité, puis échéance.
     */
    public List<OutgoingMessage> reserve(int batchSize, Duration lease, Instant now) {
        return jdbc
                .query(
                        """
                WITH due AS MATERIALIZED (
                    SELECT shop_id, id FROM notifications.outgoing_messages
                    WHERE (status = 'PENDING' AND next_attempt_at <= ?) OR (status = 'SENDING' AND lease_until < ?)
                    ORDER BY priority, next_attempt_at
                    LIMIT ?
                    FOR UPDATE SKIP LOCKED
                )
                UPDATE notifications.outgoing_messages m
                SET status = 'SENDING', lease_until = ?
                FROM due
                WHERE m.shop_id = due.shop_id AND m.id = due.id
                RETURNING m.shop_id, m.id, m.template, m.locale, m.channel, m.priority, m.next_attempt_at, m.recipient,
                          m.recipient_hint, m.fallback_email, m.variables::text AS variables, m.attempts, m.expires_at
                """,
                        (rs, row) -> new Reserved(map(rs), rs.getInt("priority"), instant(rs, "next_attempt_at")),
                        ts(now),
                        ts(now),
                        batchSize,
                        ts(now.plus(lease)))
                .stream()
                .sorted(Comparator.comparingInt(Reserved::priority).thenComparing(Reserved::dueAt))
                .map(Reserved::message)
                .toList();
    }

    public void markSent(OutgoingMessage message, String provider, String providerMessageId, Instant now) {
        update(
                message,
                "status = 'SENT', " + ERASE + ", attempts = attempts + 1, provider = ?, provider_message_id = ?,"
                        + " sent_at = ?, last_error = NULL",
                provider,
                providerMessageId,
                ts(now));
    }

    /** Remet le message en attente jusqu'à {@code nextAttemptAt} ; {@code counted} : l'essai compte dans attempts. */
    public void reschedule(
            OutgoingMessage message, String provider, String error, Instant nextAttemptAt, boolean counted) {
        update(
                message,
                "status = 'PENDING', lease_until = NULL, attempts = attempts + ?, provider = ?, last_error = ?,"
                        + " next_attempt_at = ?",
                counted ? 1 : 0,
                provider,
                shorten(error),
                ts(nextAttemptAt));
    }

    /** Le SMS a échoué : le même message repart par e-mail, essais remis à zéro. */
    public void fallBackToEmail(OutgoingMessage message, String provider, String error, Instant now) {
        String email = message.fallbackEmail();
        update(
                message,
                "status = 'PENDING', lease_until = NULL, channel = 'EMAIL', recipient = ?, recipient_hash = ?,"
                        + " recipient_hint = ?, fallback_email = NULL, fallback_used = true, attempts = 0,"
                        + " provider = ?, last_error = ?, next_attempt_at = ?",
                email,
                hasher.hash(email),
                hasher.hint(email),
                provider,
                shorten(error),
                ts(now));
    }

    public void fail(OutgoingMessage message, String provider, String error) {
        update(message, "status = 'FAILED', " + ERASE + ", provider = ?, last_error = ?", provider, shorten(error));
    }

    /** Message non envoyé parce qu'aucun canal n'est disponible (pas de route SMS et pas d'e-mail de repli). */
    public void skip(OutgoingMessage message, String reason) {
        update(message, "status = 'SKIPPED', " + ERASE + ", last_error = ?", shorten(reason));
    }

    /**
     * Annule les messages au client pas encore partis vers ces destinataires, dans une boutique, et les vide. Un envoi
     * déjà en cours n'est ni noté ni retenté.
     */
    public int cancelCustomerMessages(UUID shopId, Collection<String> recipients) {
        int cancelled = 0;
        for (String recipient : recipients) {
            cancelled += jdbc.update(
                    "UPDATE notifications.outgoing_messages SET status = 'SKIPPED', " + ERASE
                            + ", last_error = 'customer-erased' WHERE shop_id = ? AND recipient_hash = ?"
                            + " AND recipient_role = 'CUSTOMER' AND status IN ('PENDING', 'SENDING')",
                    shopId,
                    hasher.hash(recipient));
        }
        return cancelled;
    }

    /** Âge en secondes du plus ancien message dû d'un canal ; 0 si rien n'attend. */
    public double oldestPendingAgeSeconds(Channel channel, Instant now) {
        Double age = jdbc.queryForObject("""
                SELECT extract(epoch FROM (?::timestamptz - min(next_attempt_at)))::float8
                FROM notifications.outgoing_messages
                WHERE status IN ('PENDING', 'SENDING') AND channel = ? AND next_attempt_at <= ?
                """, Double.class, ts(now), channel.name(), ts(now));
        return age == null ? 0 : Math.max(age, 0);
    }

    /** Supprime les messages à l'état final plus anciens que {@code before}. */
    public int deleteFinishedBefore(Instant before) {
        return jdbc.update(
                "DELETE FROM notifications.outgoing_messages"
                        + " WHERE status IN ('SENT', 'FAILED', 'SKIPPED') AND updated_at < ?",
                ts(before));
    }

    private void update(OutgoingMessage message, String set, Object... args) {
        Object[] all = new Object[args.length + 2];
        System.arraycopy(args, 0, all, 0, args.length);
        all[args.length] = message.shopId();
        all[args.length + 1] = message.id();
        jdbc.update(
                "UPDATE notifications.outgoing_messages SET " + set
                        + " WHERE shop_id = ? AND id = ? AND status = 'SENDING'",
                all);
    }

    private OutgoingMessage map(ResultSet rs) throws SQLException {
        String variables = rs.getString("variables");
        return new OutgoingMessage(
                rs.getObject("shop_id", UUID.class),
                rs.getObject("id", UUID.class),
                rs.getString("template"),
                rs.getString("locale"),
                Channel.valueOf(rs.getString("channel")),
                rs.getString("recipient"),
                rs.getString("recipient_hint"),
                rs.getString("fallback_email"),
                variables == null ? Map.of() : json.readValue(variables, VARIABLES),
                rs.getInt("attempts"),
                instant(rs, "expires_at"));
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        return rs.getObject(column, OffsetDateTime.class).toInstant();
    }

    private static OffsetDateTime ts(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }

    /** Pas de données personnelles ni de texte long dans last_error. */
    private static String shorten(String error) {
        if (error == null) {
            return null;
        }
        String masked = Masking.mask(error);
        return masked.length() <= ERROR_LENGTH ? masked : masked.substring(0, ERROR_LENGTH);
    }

    private record Reserved(OutgoingMessage message, int priority, Instant dueAt) {}
}
