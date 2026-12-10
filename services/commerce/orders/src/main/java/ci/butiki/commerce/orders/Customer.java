package ci.butiki.commerce.orders;

import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Client d'une commande : un téléphone au format international suffit (commande en invité) ; {@code accountId}
 * est renseigné quand il est connecté.
 */
public record Customer(UUID accountId, String phone, String name) {

    private static final Pattern E164 = Pattern.compile("^\\+[1-9][0-9]{7,14}$");

    public Customer {
        Objects.requireNonNull(phone, "phone");
        if (!E164.matcher(phone).matches()) {
            throw new IllegalArgumentException("Téléphone attendu au format international (+225…)");
        }
    }
}
