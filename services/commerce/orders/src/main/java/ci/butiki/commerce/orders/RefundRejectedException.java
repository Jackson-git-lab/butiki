package ci.butiki.commerce.orders;

import java.util.List;

/** Demande de remboursement incohérente avec la commande ; {@code fields} nomme les champs en cause. */
public class RefundRejectedException extends RuntimeException {

    private final List<String> fields;

    RefundRejectedException(List<String> fields) {
        super("Remboursement refusé : " + fields);
        this.fields = fields;
    }

    public List<String> getFields() {
        return fields;
    }
}
