package ci.butiki.commerce.shop;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Identité du vendeur, montrée aux clients dans les conditions de vente (loi n° 2013-546, art. 5 et 6). Enregistrée
 * en JSON dans la boutique : toujours lue avec elle, jamais cherchée.
 *
 * @param sellerName nom du commerçant ou raison sociale
 * @param address adresse où l'on peut le joindre
 * @param email e-mail de contact
 * @param phone téléphone au format international, {@code +2250712345678}
 * @param rccm numéro au registre du commerce, si l'entreprise est immatriculée
 * @param taxpayerNumber numéro de compte contribuable, si assujetti à la TVA
 * @param shareCapital capital social, en texte libre (« 1 000 000 FCFA »)
 * @param taxesIncluded les prix affichés incluent les taxes (art. 6) ; oui si absent
 */
public record SellerLegalInfo(
        @Schema(example = "Awa Koné", requiredMode = Schema.RequiredMode.REQUIRED)
        String sellerName,

        @Schema(example = "Cocody Riviera 2, Abidjan", requiredMode = Schema.RequiredMode.REQUIRED)
        String address,

        @Schema(example = "awa@example.com", requiredMode = Schema.RequiredMode.REQUIRED)
        String email,

        @Schema(example = "+2250712345678", requiredMode = Schema.RequiredMode.REQUIRED)
        String phone,

        @Schema(example = "CI-ABJ-2024-B-12345") String rccm,
        String taxpayerNumber,
        String shareCapital,
        Boolean taxesIncluded) {

    private static final Pattern EMAIL = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[A-Za-z]{2,}$");
    private static final Pattern PHONE = Pattern.compile("^\\+[1-9]\\d{7,14}$");

    /** Mêmes valeurs, espaces en trop retirés, champs facultatifs vides ramenés à {@code null}. */
    SellerLegalInfo normalized() {
        return new SellerLegalInfo(
                strip(sellerName),
                strip(address),
                strip(email) == null ? null : strip(email).toLowerCase(java.util.Locale.ROOT),
                phone == null ? null : phone.replaceAll("[\\s.-]", ""),
                strip(rccm),
                strip(taxpayerNumber),
                strip(shareCapital),
                taxesIncluded == null || taxesIncluded);
    }

    /** Champs absents ou invalides, dans l'ordre du formulaire ; vide si tout va bien. */
    List<String> invalidFields() {
        var invalid = new ArrayList<String>();
        if (sellerName == null || sellerName.length() < 2 || sellerName.length() > 120) {
            invalid.add("sellerName");
        }
        if (address == null || address.length() < 5 || address.length() > 200) {
            invalid.add("address");
        }
        if (email == null || email.length() > 254 || !EMAIL.matcher(email).matches()) {
            invalid.add("email");
        }
        if (phone == null || !PHONE.matcher(phone).matches()) {
            invalid.add("phone");
        }
        if (tooLong(rccm, 40)) {
            invalid.add("rccm");
        }
        if (tooLong(taxpayerNumber, 40)) {
            invalid.add("taxpayerNumber");
        }
        if (tooLong(shareCapital, 60)) {
            invalid.add("shareCapital");
        }
        return invalid;
    }

    private static boolean tooLong(String value, int max) {
        return value != null && value.length() > max;
    }

    private static String strip(String value) {
        if (value == null) {
            return null;
        }
        String stripped = value.strip();
        return stripped.isEmpty() ? null : stripped;
    }
}
