package ci.butiki.payments.platformpayout;

import java.time.DateTimeException;
import java.time.Duration;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Virement quotidien des abonnements ({@code butiki.payments.platform-payout.*}).
 *
 * @param runAt heure locale du pays à partir de laquelle le virement du jour est préparé
 * @param maxAmount plus gros virement, en unités mineures : un total plus grand est découpé
 * @param contactHold retenue des virements quand le numéro Wave de Butiki change, avant de créer le nouveau contact
 * @param contactRetry attente avant de réessayer quand le contact n'est pas disponible
 * @param zones fuseaux horaires par pays, en plus de ceux des pays Wave
 * @param retryDelays attente avant chaque nouvel essai d'un transfert échoué ; la liste épuisée, il est bloqué
 * @param checkDelays délais successifs des renvois et des lectures sans résultat ; le dernier se répète
 * @param alertAfter âge d'un essai sans résultat au-delà duquel l'équipe est alertée
 * @param absentAfter âge à partir duquel un transfert introuvable, et refusé au renvoi, est tenu pour jamais créé
 * @param lease réservation d'une ligne pendant les appels à Jèko
 */
@ConfigurationProperties("butiki.payments.platform-payout")
record PlatformPayoutProperties(
        @DefaultValue("01:00") LocalTime runAt,
        @DefaultValue("2000000") long maxAmount,
        @DefaultValue("24h") Duration contactHold,
        @DefaultValue("5m") Duration contactRetry,
        @DefaultValue Map<String, String> zones,
        @DefaultValue({"1m", "5m", "30m", "2h", "12h"}) List<Duration> retryDelays,

        @DefaultValue({"30s", "1m", "2m", "5m", "15m", "30m"})
        List<Duration> checkDelays,

        @DefaultValue("30m") Duration alertAfter,
        @DefaultValue("30m") Duration absentAfter,
        @DefaultValue("5m") Duration lease) {

    /** Fuseaux des pays Wave (le même que {@code contracts/countries.json}). */
    private static final Map<String, String> DEFAULT_ZONES = Map.of(
            "CI", "Africa/Abidjan",
            "SN", "Africa/Dakar",
            "ML", "Africa/Bamako",
            "BF", "Africa/Ouagadougou",
            "NE", "Africa/Niamey",
            "CM", "Africa/Douala",
            "GN", "Africa/Conakry",
            "GM", "Africa/Banjul",
            "SL", "Africa/Freetown",
            "UG", "Africa/Kampala");

    PlatformPayoutProperties {
        if (checkDelays.isEmpty()) {
            throw new IllegalStateException("butiki.payments.platform-payout.check-delays ne peut pas être vide");
        }
        if (maxAmount <= 0) {
            throw new IllegalStateException("butiki.payments.platform-payout.max-amount : montant positif attendu");
        }
        zones.values().forEach(zone -> {
            try {
                ZoneId.of(zone);
            } catch (DateTimeException e) {
                throw new IllegalStateException("butiki.payments.platform-payout.zones : fuseau inconnu " + zone);
            }
        });
    }

    /** Fuseau du pays ; vide s'il n'est connu ni ici ni parmi les pays Wave. */
    Optional<ZoneId> zone(String country) {
        return Optional.ofNullable(zones.getOrDefault(country, DEFAULT_ZONES.get(country)))
                .map(ZoneId::of);
    }
}
