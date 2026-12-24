package ci.butiki.payments.review;

/** La réservation d'une ligne a expiré et un autre traitement l'a reprise : rien n'est enregistré. */
public class TakenOverException extends IllegalStateException {

    public TakenOverException(String subject) {
        super(subject + " repris par un autre traitement");
    }
}
