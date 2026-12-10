package ci.butiki.commerce.orders;

import java.util.List;

/** Le panier complet : le navigateur le garde (hors connexion aussi) et l'envoie à chaque changement. */
public record CartRequest(List<CartLine> lines) {}
