package ci.butiki.identity.account;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/**
 * Domaines d'adresses e-mail jetables (yopmail.com, mailinator.com…), lus dans {@code domaines-jetables.txt}. Ces
 * adresses servent surtout à ouvrir des boutiques en série : on les refuse.
 *
 * <p>Un sous-domaine d'un domaine de la liste est refusé aussi ({@code abc.yopmail.com}).
 */
@Component
public class DisposableEmailDomains {

    private static final String RESOURCE = "domaines-jetables.txt";

    private final Set<String> domains;

    public DisposableEmailDomains() {
        this(load());
    }

    DisposableEmailDomains(Set<String> domains) {
        this.domains = Set.copyOf(domains);
    }

    /** @param email adresse déjà normalisée ({@link Emails#normalize}) */
    public boolean isDisposable(String email) {
        String domain = email.substring(email.lastIndexOf('@') + 1);
        while (true) {
            if (domains.contains(domain)) {
                return true;
            }
            int dot = domain.indexOf('.');
            if (dot < 0) {
                return false;
            }
            domain = domain.substring(dot + 1);
        }
    }

    int size() {
        return domains.size();
    }

    private static Set<String> load() {
        var loaded = new HashSet<String>();
        try (var reader = new BufferedReader(
                new InputStreamReader(new ClassPathResource(RESOURCE).getInputStream(), StandardCharsets.UTF_8))) {
            reader.lines()
                    .map(String::strip)
                    .filter(line -> !line.isEmpty() && !line.startsWith("#"))
                    .map(String::toLowerCase)
                    .forEach(loaded::add);
        } catch (IOException e) {
            throw new UncheckedIOException("Liste " + RESOURCE + " illisible", e);
        }
        return loaded;
    }
}
