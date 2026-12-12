package ci.butiki.payments.jeko;

import java.util.List;

/** Ville et ses communes, avec les identifiants attendus à l'inscription. */
public record City(String id, String name, List<Item> municipalities) {

    public record Item(String id, String name) {}
}
