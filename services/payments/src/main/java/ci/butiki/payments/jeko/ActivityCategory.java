package ci.butiki.payments.jeko;

import java.util.List;

/** Catégorie d'activité et ses activités, avec les identifiants attendus à l'inscription. */
public record ActivityCategory(String id, String name, List<Item> activities) {

    public record Item(String id, String name) {}
}
