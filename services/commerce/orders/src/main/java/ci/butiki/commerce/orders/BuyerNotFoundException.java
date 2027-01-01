package ci.butiki.commerce.orders;

/** Boutique hors ligne, ou commande qui n'est pas au compte demandeur. */
class BuyerNotFoundException extends RuntimeException {

    private final String code;

    BuyerNotFoundException(String code, String title) {
        super(title);
        this.code = code;
    }

    String code() {
        return code;
    }
}
