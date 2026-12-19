package ci.butiki.identity.mfa;

import java.time.Instant;
import java.util.UUID;

/**
 * Qui agit : compte et session du jeton, moment de la connexion ({@code auth_time}), adresse IP (seule son empreinte
 * est gardée dans le journal) et navigateur.
 */
public record Caller(UUID accountId, UUID sessionId, Instant authTime, String ip, String userAgent) {}
