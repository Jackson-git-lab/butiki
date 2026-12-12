package ci.butiki.payments.jeko;

import java.time.LocalDate;

/**
 * Inscription d'un commerçant. Ces données d'identité sont transmises à Jèko sans être gardées ni journalisées.
 *
 * <p>Les noms des composants sont ceux des champs attendus par Jèko.
 */
public record BusinessOnboarding(Owner owner, Activity business) {

    @Override
    public String toString() {
        return "BusinessOnboarding[***]";
    }

    public record Owner(
            String phone,
            String firstName,
            String lastName,
            String sex,
            LocalDate birthDate,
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
    public record Activity(
            String name,
            String category,
            String categoryActivity,
            String address,
            String city,
            String municipality,
            long estimatedRevenueLow,
            long estimatedRevenueHigh) {}
}
