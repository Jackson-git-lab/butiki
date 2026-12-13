package ci.butiki.payments.payout;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Reversements ({@code butiki.payments.payout.*}).
 *
 * @param retryDelays attente avant chaque nouvel essai d'un transfert échoué ; la liste épuisée, il est bloqué
 * @param checkDelays délais successifs des renvois et des lectures sans résultat ; le dernier se répète
 * @param alertAfter âge d'un essai sans résultat au-delà duquel l'équipe est alertée
 * @param absentAfter âge à partir duquel un transfert introuvable, et refusé au renvoi, est tenu pour jamais créé
 * @param lease réservation d'une ligne pendant les appels à Jèko
 */
@ConfigurationProperties("butiki.payments.payout")
record PayoutProperties(
        @DefaultValue({"1m", "5m", "30m", "2h", "12h"}) List<Duration> retryDelays,

        @DefaultValue({"30s", "1m", "2m", "5m", "15m", "30m"})
        List<Duration> checkDelays,

        @DefaultValue("30m") Duration alertAfter,
        @DefaultValue("30m") Duration absentAfter,
        @DefaultValue("5m") Duration lease) {

    PayoutProperties {
        if (checkDelays.isEmpty()) {
            throw new IllegalStateException("butiki.payments.payout.check-delays ne peut pas être vide");
        }
    }
}
