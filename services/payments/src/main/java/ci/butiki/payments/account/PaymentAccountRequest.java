package ci.butiki.payments.account;

import ci.butiki.payments.jeko.BusinessOnboarding;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Formulaire d'inscription. L'identité du propriétaire est transmise à Jèko sans être gardée ni journalisée.
 *
 * @param payoutNumber numéro Wave qui recevra les reversements, au format international
 * @param payoutNumberCode code reçu sur ce numéro ; exigé seulement quand il remplace un numéro déjà enregistré
 */
record PaymentAccountRequest(String payoutNumber, String payoutNumberCode, Owner owner, Activity business) {

    private static final Pattern PHONE = Pattern.compile("\\+[1-9]\\d{7,14}");
    private static final Pattern ALPHA3 = Pattern.compile("[A-Z]{3}");
    private static final int MAX_LENGTH = 200;

    @Override
    public String toString() {
        return "PaymentAccountRequest[***]";
    }

    /** {@code birthDate} au format AAAA-MM-JJ ; lue ici pour qu'aucun message d'erreur ne la répète. */
    record Owner(
            String phone,
            String firstName,
            String lastName,
            String sex,
            String birthDate,
            String birthPlace,
            String nationality,
            String countryOfResidence,
            String city,
            String municipality,
            String address) {

        @Override
        public String toString() {
            return "Owner[***]";
        }
    }

    /** {@code category}, {@code categoryActivity}, {@code city} et {@code municipality} sont des identifiants Jèko. */
    record Activity(
            String name,
            String category,
            String categoryActivity,
            String address,
            String city,
            String municipality,
            Long estimatedRevenueLow,
            Long estimatedRevenueHigh) {

        @Override
        public String toString() {
            return "Activity[***]";
        }
    }

    /** @throws AccountRejectedException avec les noms des champs en cause */
    BusinessOnboarding toOnboarding(LocalDate today) {
        List<String> invalid = new ArrayList<>();
        check(invalid, "payoutNumber", phone(payoutNumber));
        if (owner == null || business == null) {
            check(invalid, "owner", owner != null);
            check(invalid, "business", business != null);
            throw AccountRejectedException.invalid(invalid);
        }
        check(invalid, "owner.phone", phone(owner.phone));
        check(invalid, "owner.firstName", text(owner.firstName));
        check(invalid, "owner.lastName", text(owner.lastName));
        check(invalid, "owner.sex", "M".equals(owner.sex) || "F".equals(owner.sex));
        LocalDate birthDate = date(owner.birthDate);
        check(invalid, "owner.birthDate", birthDate != null && birthDate.isBefore(today));
        check(invalid, "owner.birthPlace", text(owner.birthPlace));
        check(invalid, "owner.nationality", alpha3(owner.nationality));
        check(invalid, "owner.countryOfResidence", alpha3(owner.countryOfResidence));
        check(invalid, "owner.city", text(owner.city));
        check(invalid, "owner.municipality", text(owner.municipality));
        check(invalid, "owner.address", text(owner.address));
        check(invalid, "business.name", text(business.name));
        check(invalid, "business.category", text(business.category));
        check(invalid, "business.categoryActivity", text(business.categoryActivity));
        check(invalid, "business.address", text(business.address));
        check(invalid, "business.city", text(business.city));
        check(invalid, "business.municipality", text(business.municipality));
        Long low = business.estimatedRevenueLow;
        Long high = business.estimatedRevenueHigh;
        check(invalid, "business.estimatedRevenueLow", low != null && low >= 0);
        check(invalid, "business.estimatedRevenueHigh", high != null && low != null && high >= low);
        if (!invalid.isEmpty()) {
            throw AccountRejectedException.invalid(invalid);
        }
        return new BusinessOnboarding(
                new BusinessOnboarding.Owner(
                        owner.phone,
                        owner.firstName.strip(),
                        owner.lastName.strip(),
                        owner.sex,
                        birthDate,
                        owner.birthPlace.strip(),
                        owner.nationality,
                        owner.countryOfResidence,
                        owner.city.strip(),
                        owner.municipality.strip(),
                        owner.address.strip()),
                new BusinessOnboarding.Activity(
                        business.name.strip(),
                        business.category,
                        business.categoryActivity,
                        business.address.strip(),
                        business.city,
                        business.municipality,
                        low,
                        high));
    }

    private static void check(List<String> invalid, String field, boolean valid) {
        if (!valid) {
            invalid.add(field);
        }
    }

    static boolean phone(String value) {
        return value != null && PHONE.matcher(value).matches();
    }

    private static boolean alpha3(String value) {
        return value != null && ALPHA3.matcher(value).matches();
    }

    private static boolean text(String value) {
        return value != null && !value.isBlank() && value.length() <= MAX_LENGTH;
    }

    private static LocalDate date(String value) {
        try {
            return value == null ? null : LocalDate.parse(value);
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}
