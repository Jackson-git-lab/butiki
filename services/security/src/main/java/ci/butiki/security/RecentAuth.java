package ci.butiki.security;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Action sensible : exige une authentification récente, lue dans le claim {@code auth_time} du jeton (la connexion ou
 * la dernière saisie du code de validation en deux étapes). Sinon la réponse est 403
 * {@code auth.reauthentication-required} et le front redemande le code.
 *
 * <p>Posée sur une méthode de contrôleur, ou sur le contrôleur entier.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.METHOD, ElementType.TYPE})
public @interface RecentAuth {

    /** Ancienneté maximale de l'authentification, en secondes (10 minutes par défaut, comme la validation en deux étapes). */
    long maxAgeSeconds() default 600;
}
