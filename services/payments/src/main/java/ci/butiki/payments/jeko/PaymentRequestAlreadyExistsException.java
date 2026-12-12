package ci.butiki.payments.jeko;

/** Une demande de paiement existe déjà avec cette référence. */
public class PaymentRequestAlreadyExistsException extends JekoException {

    PaymentRequestAlreadyExistsException(String errorId) {
        super(Outcome.REJECTED, 409, errorId, false, null, null);
    }
}
