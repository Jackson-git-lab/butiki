package ci.butiki.commerce.catalog;

/**
 * Échec d'une image de l'import. Le code est le seul détail rendu à l'utilisateur : ni adresse résolue, ni message
 * du serveur distant, pour ne rien révéler du réseau interne.
 */
final class ImageFailure extends RuntimeException {

    static final String BLOCKED = "image-blocked";
    static final String TOO_LARGE = "image-too-large";
    static final String UNREACHABLE = "image-unreachable";
    static final String INVALID = "image-invalid";

    private final String code;

    ImageFailure(String code) {
        super(code, null, false, false);
        this.code = code;
    }

    String code() {
        return code;
    }
}
