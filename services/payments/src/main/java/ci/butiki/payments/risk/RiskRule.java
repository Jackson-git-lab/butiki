package ci.butiki.payments.risk;

import java.time.Duration;

/** Les règles du moteur, avec leur réglage par défaut ({@code butiki.risk.rules.<règle>.*} les remplace). */
enum RiskRule {
    PHONE_BURST(SubjectType.ORDER, 3, Duration.ofHours(1), 10),
    PHONE_MULTI_SHOP(SubjectType.ORDER, 3, Duration.ofHours(24), 25),
    IP_BURST(SubjectType.ORDER, 10, Duration.ofHours(1), 15),
    PAYMENT_FAILURES(SubjectType.ORDER, 3, Duration.ofMinutes(30), 15),
    /** Seuil : multiple de la médiane des commandes payées de la boutique. */
    AMOUNT_OUTLIER(SubjectType.ORDER, 5, Duration.ofDays(30), 20),
    REFUND_SERIES(SubjectType.SHOP, 3, Duration.ofHours(24), 30),
    PAYER_REFUNDED(SubjectType.ORDER, 2, Duration.ofDays(7), 20),
    /** Seuil : commandes payées dans la fenêtre. */
    NEW_SHOP_VOLUME(SubjectType.SHOP, 30, Duration.ofHours(24), 40),
    COD_CANCELLED(SubjectType.ORDER, 3, Duration.ofDays(30), 15),
    PAYER_MISMATCH(SubjectType.ORDER, 1, Duration.ofDays(1), 5),
    NAME_VARIANCE(SubjectType.ORDER, 3, Duration.ofDays(7), 10),
    AMOUNT_MISMATCH(SubjectType.ORDER, 1, Duration.ofDays(1), 80);

    final SubjectType subject;
    final int threshold;
    final Duration window;
    final int points;

    RiskRule(SubjectType subject, int threshold, Duration window, int points) {
        this.subject = subject;
        this.threshold = threshold;
        this.window = window;
        this.points = points;
    }
}
