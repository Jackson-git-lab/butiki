package ci.butiki.payments.jeko;

/** Un transfert existe déjà avec cette référence : le retrouver et suivre son statut, ne pas en créer un autre. */
public class TransferAlreadyExistsException extends JekoException {

    TransferAlreadyExistsException(String errorId) {
        super(Outcome.REJECTED, 409, errorId, false, null, null);
    }
}
