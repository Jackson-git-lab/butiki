package ci.butiki.notifications.dispatch;

import ci.butiki.notifications.Channel;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Message réservé par un répartiteur. Contient les données personnelles (numéro, adresse de repli, variables) : on ne
 * l'écrit jamais dans un journal ; {@code hint} est la forme masquée du destinataire.
 */
public record OutgoingMessage(
        UUID shopId,
        UUID id,
        String template,
        String locale,
        Channel channel,
        String recipient,
        String hint,
        String fallbackEmail,
        Map<String, String> variables,
        int attempts,
        Instant expiresAt) {}
