package ci.butiki.security;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Ouvre une route de boutique aux employés qui ont l'une de ces permissions. Sans cette annotation, seul le
 * propriétaire passe.
 *
 * <p>Sans valeur : tout employé qui a au moins une permission.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE, ElementType.METHOD})
public @interface StaffAccess {

    StaffPermission[] value() default {};
}
