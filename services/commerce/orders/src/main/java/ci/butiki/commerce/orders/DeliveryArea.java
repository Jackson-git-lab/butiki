package ci.butiki.commerce.orders;

import jakarta.persistence.Embeddable;
import java.text.Normalizer;
import java.util.Locale;

/**
 * Commune ou quartier couvert par une zone. {@code nameKey} sert aux comparaisons : « Port-Bouët »,
 * « port bouet » et « PORT-BOUET » désignent la même commune.
 */
@Embeddable
public class DeliveryArea {

    private String name;
    private String nameKey;

    protected DeliveryArea() {}

    DeliveryArea(String name) {
        this.name = name.strip().replaceAll("\\s+", " ");
        this.nameKey = key(name);
    }

    /** Minuscules, sans accents, tirets et apostrophes remplacés par des espaces, espaces simples. */
    static String key(String name) {
        String plain = Normalizer.normalize(name, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return plain.toLowerCase(Locale.ROOT)
                .replaceAll("[-'’]", " ")
                .replaceAll("\\s+", " ")
                .strip();
    }

    public String getName() {
        return name;
    }

    String getNameKey() {
        return nameKey;
    }
}
