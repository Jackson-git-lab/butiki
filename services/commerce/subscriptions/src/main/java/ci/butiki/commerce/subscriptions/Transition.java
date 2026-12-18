package ci.butiki.commerce.subscriptions;

import java.util.Map;

/**
 * Résultat d'un pas de {@link Lifecycle}.
 *
 * @param type nom écrit au journal ; {@code null} pour un simple report de date, qui n'est pas journalisé
 */
record Transition(Subscription after, String type, Map<String, Object> detail) {

    static Transition of(Subscription after, String type, Map<String, Object> detail) {
        return new Transition(after, type, detail);
    }
}
