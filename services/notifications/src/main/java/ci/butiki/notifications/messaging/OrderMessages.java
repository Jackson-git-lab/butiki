package ci.butiki.notifications.messaging;

import ci.butiki.notifications.Amounts;
import ci.butiki.notifications.Channel;
import ci.butiki.notifications.dispatch.NewMessage;
import ci.butiki.notifications.dispatch.OutgoingMessageStore;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Currency;
import java.util.Map;

/** Met en file les SMS d'une commande, à appeler dans la transaction qui marque l'événement comme traité. */
class OrderMessages {

    static final String CUSTOMER = "CUSTOMER";
    static final String MERCHANT = "MERCHANT";

    private final OutgoingMessageStore store;
    private final Duration expireAfter;
    private final Clock clock;

    OrderMessages(OutgoingMessageStore store, Duration expireAfter, Clock clock) {
        this.store = store;
        this.expireAfter = expireAfter;
        this.clock = clock;
    }

    void sms(EventEnvelope event, String template, String role, String locale, String phone, Map<String, String> vars) {
        Instant now = clock.instant();
        store.enqueue(
                new NewMessage(
                        event.shopId(),
                        event.id(),
                        template,
                        role,
                        locale,
                        Channel.SMS,
                        1,
                        phone,
                        null,
                        vars,
                        now.plus(expireAfter)),
                now);
    }

    /** Montant formaté ; une devise inconnue rend l'événement inutilisable. */
    static String total(long amount, String currency, String locale) {
        try {
            Currency.getInstance(currency);
        } catch (IllegalArgumentException e) {
            throw new InvalidEventException("currency invalide", e);
        }
        return Amounts.format(amount, currency, locale);
    }
}
