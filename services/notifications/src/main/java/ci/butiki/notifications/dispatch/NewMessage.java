package ci.butiki.notifications.dispatch;

import ci.butiki.notifications.Channel;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Message à mettre en file.
 *
 * @param sourceEventId événement qui demande le message
 * @param template nom du gabarit
 * @param recipientRole CUSTOMER ou MERCHANT ; avec les trois champs précédents, il rend la demande unique
 * @param channel canal de départ
 * @param priority 1 transactionnel, 9 marketing
 * @param recipient numéro E.164 (SMS) ou adresse (e-mail)
 * @param fallbackEmail adresse de repli si le SMS échoue, ou {@code null}
 * @param variables valeurs du gabarit
 * @param expiresAt au-delà, le message n'est plus envoyé
 */
public record NewMessage(
        UUID shopId,
        UUID sourceEventId,
        String template,
        String recipientRole,
        String locale,
        Channel channel,
        int priority,
        String recipient,
        String fallbackEmail,
        Map<String, String> variables,
        Instant expiresAt) {}
