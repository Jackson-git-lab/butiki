package ci.butiki.payments.account;

import java.util.List;

/** Demande sur un compte de paiement refusée, avec un code stable pour l'API (voir {@link PaymentAccountErrors}). */
class AccountRejectedException extends RuntimeException {

    enum Reason {
        INVALID,
        COUNTRY_UNAVAILABLE,
        UNAVAILABLE,
        EXISTING_JEKO_ACCOUNT,
        ALREADY_ACTIVE,
        INCOMPLETE,
        BUSY,
        NOT_READY,
        SAME_NUMBER,
        NO_CHANGE,
        CHANGED_RECENTLY,
        LOGIN_TOO_OLD,
        NUMBER_CODE_REQUIRED,
        CLOSED
    }

    private final Reason reason;
    private final List<String> fields;

    AccountRejectedException(Reason reason) {
        this(reason, List.of());
    }

    private AccountRejectedException(Reason reason, List<String> fields) {
        super(reason.name());
        this.reason = reason;
        this.fields = List.copyOf(fields);
    }

    /** Ne porte que les noms des champs, jamais leurs valeurs. */
    static AccountRejectedException invalid(List<String> fields) {
        return new AccountRejectedException(Reason.INVALID, fields);
    }

    Reason reason() {
        return reason;
    }

    List<String> fields() {
        return fields;
    }
}
