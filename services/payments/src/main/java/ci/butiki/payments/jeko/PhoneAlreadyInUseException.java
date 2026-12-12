package ci.butiki.payments.jeko;

/** Le numéro a déjà un compte Jèko : il faut un rattachement, pas une inscription. */
public class PhoneAlreadyInUseException extends JekoException {

    PhoneAlreadyInUseException() {
        super(Outcome.REJECTED, 409, "phone_already_in_use", false, null, null);
    }
}
