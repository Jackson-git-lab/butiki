package ci.butiki.payments.webhook;

import java.util.UUID;
import tools.jackson.databind.JsonNode;

/**
 * Traitement d'un type de webhook. Le corps sert seulement à savoir quoi relire : le résultat est toujours lu chez
 * Jèko, et un même webhook peut être traité plusieurs fois sans effet de plus.
 */
public interface JekoEventHandler {

    /** Valeur de l'en-tête {@code Jeko-Event}. */
    String event();

    /** @return faux si le résultat n'a pas pu être lu : le webhook sera repris plus tard */
    boolean handle(UUID shopId, JsonNode body);
}
