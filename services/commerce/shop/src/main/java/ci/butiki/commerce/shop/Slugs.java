package ci.butiki.commerce.shop;

import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Règles d'une adresse de boutique ({@code <slug>.butiki.ci}), les mêmes que la contrainte
 * {@code ck_shops_slug_format} : 3 à 40 caractères, minuscules sans accents, chiffres et tirets simples, ni au
 * début ni à la fin.
 */
final class Slugs {

    private static final Pattern FORMAT = Pattern.compile("^[a-z0-9][a-z0-9-]{1,38}[a-z0-9]$");

    /**
     * Sous-domaines gardés pour Butiki ou trompeurs pour un acheteur (une boutique « paiement » ou « wave » pourrait
     * passer pour un service officiel).
     */
    private static final Set<String> RESERVED = Set.of(
            "www",
            "api",
            "app",
            "pro",
            "admin",
            "administration",
            "backoffice",
            "back-office",
            "dashboard",
            "tableau-de-bord",
            "butiki",
            "aide",
            "help",
            "support",
            "contact",
            "blog",
            "docs",
            "doc",
            "status",
            "statut",
            "mail",
            "email",
            "smtp",
            "webmail",
            "ftp",
            "ns1",
            "ns2",
            "cdn",
            "static",
            "assets",
            "media",
            "images",
            "img",
            "auth",
            "login",
            "connexion",
            "inscription",
            "compte",
            "account",
            "mon-compte",
            "paiement",
            "paiements",
            "payment",
            "payments",
            "pay",
            "checkout",
            "panier",
            "cart",
            "commande",
            "commandes",
            "shop",
            "shops",
            "boutique",
            "boutiques",
            "store",
            "vitrine",
            "securite",
            "security",
            "legal",
            "cgu",
            "cgv",
            "confidentialite",
            "privacy",
            "test",
            "demo",
            "dev",
            "staging",
            "prod",
            "sandbox",
            "wave",
            "orange",
            "orange-money",
            "mtn",
            "moov",
            "paystack",
            "google");

    /** Pourquoi une adresse est refusée avant même de chercher si elle est prise. */
    enum Problem {
        INVALID,
        RESERVED
    }

    private Slugs() {}

    static Optional<Problem> check(String slug) {
        if (slug == null || !FORMAT.matcher(slug).matches() || slug.contains("--")) {
            return Optional.of(Problem.INVALID);
        }
        if (RESERVED.contains(slug)) {
            return Optional.of(Problem.RESERVED);
        }
        return Optional.empty();
    }
}
