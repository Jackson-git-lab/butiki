package ci.butiki.payments.review;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Décisions de l'équipe ({@code butiki.payments.review.*}).
 *
 * @param notSentAfter âge minimal du dernier envoi d'un essai pour le déclarer jamais parti : le temps qu'il apparaisse chez Jèko
 */
@ConfigurationProperties("butiki.payments.review")
public record ReviewProperties(@DefaultValue("24h") Duration notSentAfter) {}
