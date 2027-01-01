package ci.butiki.commerce.shop;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Contrôle DNS d'un domaine personnalisé : la preuve de propriété (TXT {@code _butiki.<domaine>}) et l'adresse (CNAME
 * vers la cible de la plateforme, ou A/AAAA vers ses serveurs). Les deux sont exigés.
 */
class DomainCheck {

    static final String TXT_PREFIX = "_butiki.";
    static final String TXT_VALUE = "butiki-verification=";

    /** Une chaîne de CNAME plus longue est tenue pour fausse. */
    private static final int MAX_CNAMES = 5;

    private final DnsLookup dns;
    private final String target;
    private final List<String> addresses;

    /**
     * @param target nom que le commerçant donne à son CNAME
     * @param addresses adresses des serveurs ; vide : celles de {@code target}
     */
    DomainCheck(DnsLookup dns, String target, List<String> addresses) {
        this.dns = dns;
        this.target = target.toLowerCase(Locale.ROOT);
        this.addresses = addresses;
    }

    /** Liste vide : tout est en ordre. {@code RESOLVER_UNAVAILABLE} seul : on ne sait rien. */
    List<DomainProblem> check(String host, String token) {
        try {
            var problems = new ArrayList<DomainProblem>(2);
            List<String> texts = dns.lookup(TXT_PREFIX + host, "TXT").stream()
                    // Une valeur longue arrive en plusieurs chaînes entre guillemets.
                    .map(text -> text.replace("\"", "").replace(" ", ""))
                    .toList();
            if (texts.isEmpty()) {
                problems.add(DomainProblem.TXT_MISSING);
            } else if (!texts.contains(TXT_VALUE + token)) {
                problems.add(DomainProblem.TXT_MISMATCH);
            }
            routing(host, problems);
            return List.copyOf(problems);
        } catch (DnsLookup.Unavailable e) {
            return List.of(DomainProblem.RESOLVER_UNAVAILABLE);
        }
    }

    private void routing(String host, List<DomainProblem> problems) {
        String name = host;
        for (int hop = 0; hop < MAX_CNAMES; hop++) {
            List<String> aliases = dns.lookup(name, "CNAME");
            if (aliases.isEmpty()) {
                break;
            }
            name = aliases.getFirst().toLowerCase(Locale.ROOT).replaceFirst("\\.$", "");
            if (name.equals(target)) {
                return;
            }
        }
        Set<InetAddress> found = addressesOf(name);
        if (found.isEmpty()) {
            problems.add(DomainProblem.TARGET_MISSING);
            return;
        }
        Set<InetAddress> expected = addresses.isEmpty()
                ? addressesOf(target)
                : addresses.stream().map(DomainCheck::literal).collect(Collectors.toSet());
        // Toutes : une seule adresse étrangère suffit à faire échouer l'émission du certificat.
        if (!expected.containsAll(found)) {
            problems.add(DomainProblem.TARGET_WRONG);
        }
    }

    private Set<InetAddress> addressesOf(String name) {
        return Stream.concat(dns.lookup(name, "A").stream(), dns.lookup(name, "AAAA").stream())
                .map(DomainCheck::literal)
                .collect(Collectors.toSet());
    }

    /** Les valeurs viennent d'enregistrements A et AAAA ou de la configuration : des chiffres, sans résolution. */
    private static InetAddress literal(String address) {
        try {
            return InetAddress.getByName(address.strip());
        } catch (UnknownHostException e) {
            throw new IllegalStateException("Adresse IP invalide : " + address, e);
        }
    }
}
