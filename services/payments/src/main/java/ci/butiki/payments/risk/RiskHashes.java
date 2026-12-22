package ci.butiki.payments.risk;

import ci.butiki.payments.secrets.NumberFingerprint;
import java.text.Normalizer;
import java.util.Locale;

/** Empreintes du numéro et du nom, de même clé que {@code payer_number_hash}. */
class RiskHashes {

    private final NumberFingerprint fingerprint;

    RiskHashes(NumberFingerprint fingerprint) {
        this.fingerprint = fingerprint;
    }

    /** Numéro réduit à ses chiffres, précédés de « + » : les espaces et tirets ne changent pas l'empreinte. */
    String phone(String number) {
        if (number == null) {
            return null;
        }
        String digits = number.replaceAll("\\D", "");
        return digits.isEmpty() ? null : fingerprint.of("+" + digits);
    }

    /** Nom sans accents ni casse ni ponctuation, mots dans l'ordre : « Awa  KONÉ » et « awa koné » sont le même. */
    String name(String name) {
        if (name == null) {
            return null;
        }
        String plain = Normalizer.normalize(name, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^\\p{L}\\p{N}]+", " ")
                .strip();
        return plain.isEmpty() ? null : fingerprint.of("nom:" + plain);
    }
}
