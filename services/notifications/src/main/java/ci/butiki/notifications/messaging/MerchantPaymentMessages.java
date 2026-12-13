package ci.butiki.notifications.messaging;

import ci.butiki.notifications.Countries;
import ci.butiki.notifications.contact.MerchantContacts;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Choisit le canal d'un message au commerçant sur ses paiements : e-mail s'il a une adresse, sinon SMS. En mode complet
 * ({@code butiki.notifications.reduced-sms=false}), le SMS passe avant l'e-mail.
 */
class MerchantPaymentMessages {

    private static final Logger LOG = LoggerFactory.getLogger(MerchantPaymentMessages.class);

    private final OrderMessages messages;
    private final boolean reducedSms;

    MerchantPaymentMessages(OrderMessages messages, boolean reducedSms) {
        this.messages = messages;
        this.reducedSms = reducedSms;
    }

    /** @param worthAnSms faux : en mode économe, le message n'est envoyé que par e-mail */
    void send(
            EventEnvelope event,
            String template,
            MerchantContacts.Contact contact,
            Map<String, String> vars,
            boolean worthAnSms) {
        String locale = Countries.languageOf(contact.shopCountry(), contact.phone());
        if (contact.email() != null && (reducedSms || contact.phone() == null)) {
            messages.email(event, template, OrderMessages.MERCHANT, locale, contact.email(), vars);
        } else if (contact.phone() != null && (worthAnSms || !reducedSms)) {
            messages.sms(event, template, OrderMessages.MERCHANT, locale, contact.phone(), vars);
        } else {
            LOG.info("Événement {} : pas de message au commerçant ({})", event.id(), template);
        }
    }
}
