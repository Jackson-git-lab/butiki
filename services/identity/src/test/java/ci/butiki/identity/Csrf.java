package ci.butiki.identity;

/**
 * Ce que fait le front avant un POST : le cookie {@code XSRF-TOKEN} et la même valeur dans l'en-tête
 * {@code X-XSRF-TOKEN}.
 */
public final class Csrf {

    public static final String HEADER = "X-XSRF-TOKEN";
    public static final String TOKEN = "jeton-csrf-de-test";
    public static final String COOKIE = "XSRF-TOKEN=" + TOKEN;

    private Csrf() {}

    /** En-tête {@code Cookie} avec le jeton CSRF en plus des cookies donnés. */
    public static String cookies(String... others) {
        return others.length == 0 ? COOKIE : String.join("; ", others) + "; " + COOKIE;
    }
}
