package ci.butiki.payments.jeko;

/**
 * Mouvement d'argent.
 *
 * @param fees frais réellement prélevés, arrondis à l'unité mineure supérieure ; {@code null} si Jèko ne les donne pas
 * @param counterpartNumber numéro du payeur ou du bénéficiaire
 */
public record Transaction(String id, OperationStatus status, Money amount, Money fees, String counterpartNumber) {

    @Override
    public String toString() {
        return "Transaction[id=" + id + ", status=" + status + ", amount=" + amount + ", fees=" + fees + "]";
    }
}
