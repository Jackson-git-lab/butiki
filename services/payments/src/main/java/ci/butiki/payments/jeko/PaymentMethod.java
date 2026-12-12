package ci.butiki.payments.jeko;

/** Moyens de paiement que Butiki utilise chez Jèko. */
public enum PaymentMethod {
    WAVE("wave");

    private final String code;

    PaymentMethod(String code) {
        this.code = code;
    }

    String code() {
        return code;
    }
}
