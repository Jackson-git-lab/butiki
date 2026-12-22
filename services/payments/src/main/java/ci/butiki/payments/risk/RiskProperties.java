package ci.butiki.payments.risk;

import java.time.Duration;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Réglages du moteur de risque. {@code shadow} (vrai par défaut) calcule tout et ouvre les dossiers, sans alerte ni
 * retenue ; hors observation, {@code autoHold} décide de la retenue des reversements. Chaque règle se règle par {@code butiki.risk.rules.<règle>.{threshold,window,points,enabled}}.
 */
@ConfigurationProperties("butiki.risk")
record RiskProperties(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("true") boolean shadow,
        Map<RiskRule, RuleSettings> rules,
        @DefaultValue("30") int logScore,
        @DefaultValue("60") int merchantScore,
        @DefaultValue("80") int reviewScore,
        /** Un signal plus ancien ne compte plus dans le score. */
        @DefaultValue("30d") Duration scoreWindow,
        /** IP_BURST : numéros distincts depuis la même adresse. */
        @DefaultValue("4") int ipDistinctPhones,
        /** PHONE_MULTI_SHOP : seuil et points du palier fort. */
        @DefaultValue("5") int multiShopStrongThreshold,
        @DefaultValue("40") int multiShopStrongPoints,
        /** AMOUNT_OUTLIER : commandes payées minimum pour que la médiane compte. */
        @DefaultValue("20") int outlierMinPaid,
        /** REFUND_SERIES : part de remboursements sur la fenêtre, avec un minimum de commandes payées. */
        @DefaultValue("20") int refundRatioPercent,
        @DefaultValue("7d") Duration refundRatioWindow,
        @DefaultValue("10") int refundRatioMinPaid,
        /** NEW_SHOP_VOLUME : âge maximal du compte de paiement. */
        @DefaultValue("14d") Duration newShopAge,
        /** AMOUNT_MISMATCH : relecture des paiements dont le montant diverge. */
        @DefaultValue("5m") Duration sweepInterval,
        @DefaultValue("1d") Duration sweepLookback,
        @DefaultValue("90d") Duration observationRetention,
        @DefaultValue("365d") Duration signalRetention,
        @DefaultValue("1095d") Duration caseRetention,
        @DefaultValue("0 30 3 * * *") String dailyCron,
        @DefaultValue AutoHold autoHold) {

    /**
     * Retenue automatique des reversements quand un dossier atteint le palier REVIEW. Sans effet en mode observation.
     *
     * @param enabled désactivée par défaut : la retenue s'allume après avoir relu les dossiers en observation
     * @param duration durée de la retenue posée à l'ouverture du palier
     * @param maxExtension durée maximale d'une prolongation décidée par un administrateur
     */
    record AutoHold(
            @DefaultValue("false") boolean enabled,
            @DefaultValue("48h") Duration duration,
            @DefaultValue("7d") Duration maxExtension) {}

    /** Valeurs facultatives : une valeur absente garde le réglage par défaut de la règle. */
    record RuleSettings(Integer threshold, Duration window, Integer points, Boolean enabled) {}

    RiskProperties {
        rules = rules == null ? Map.of() : Map.copyOf(rules);
    }

    boolean enabled(RiskRule rule) {
        RuleSettings s = rules.get(rule);
        return s == null || s.enabled() == null || s.enabled();
    }

    int threshold(RiskRule rule) {
        RuleSettings s = rules.get(rule);
        return s == null || s.threshold() == null ? rule.threshold : s.threshold();
    }

    Duration window(RiskRule rule) {
        RuleSettings s = rules.get(rule);
        return s == null || s.window() == null ? rule.window : s.window();
    }

    int points(RiskRule rule) {
        RuleSettings s = rules.get(rule);
        return s == null || s.points() == null ? rule.points : s.points();
    }

    RiskLevel level(int score) {
        if (score >= reviewScore) {
            return RiskLevel.REVIEW;
        }
        if (score >= merchantScore) {
            return RiskLevel.MERCHANT;
        }
        return score >= logScore ? RiskLevel.LOG : RiskLevel.NONE;
    }
}
