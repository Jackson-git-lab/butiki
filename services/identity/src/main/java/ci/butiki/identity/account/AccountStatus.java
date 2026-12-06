package ci.butiki.identity.account;

public enum AccountStatus {
    ACTIVE,
    /** Ne peut plus se connecter ; ses jetons sont révoqués. */
    SUSPENDED
}
