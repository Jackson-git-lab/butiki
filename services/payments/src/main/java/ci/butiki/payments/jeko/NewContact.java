package ci.butiki.payments.jeko;

/** Bénéficiaire Mobile Money ; {@code number} au format international. */
public record NewContact(String name, PaymentMethod method, String number) {

    @Override
    public String toString() {
        return "NewContact[method=" + method + "]";
    }
}
