package ci.butiki.commerce.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import ci.butiki.commerce.tenancy.Country;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class ProhibitedProductsTest {

    private final ProhibitedProducts prohibited = new ProhibitedProducts(new ProhibitedProducts.Referential(
            null,
            List.of(
                    new ProhibitedProducts.Entry("WEAPONS", List.of("arme à feu", "fusil"), List.of()),
                    new ProhibitedProducts.Entry("LOCAL", List.of("khat"), List.of("SN")))));

    @Test
    void findsWholeWordsWhateverTheCaseAccentsAndPlural() {
        var found = prohibited.find(Arrays.asList("ARMES A FEU de collection", null, "Deux fusils"));

        assertThat(found).extracting(ProhibitedProducts.Match::word).containsExactly("arme à feu", "fusil");
    }

    @Test
    void aWordInsideAnotherIsNotAMatch() {
        assertThat(prohibited.find(List.of("Fusillade de couleurs", "arme à feuilles")))
                .isEmpty();
    }

    @Test
    void aMatchKeepsItsCountries() {
        var match = prohibited.find(List.of("Khat frais")).getFirst();

        assertThat(match.appliesIn("SN")).isTrue();
        assertThat(match.appliesIn("CI")).isFalse();
    }

    @Test
    void theCommittedListOnlyNamesCoveredCountriesAndIsNotYetReviewed() {
        var referential = ProhibitedProducts.load();
        var covered = Arrays.stream(Country.values()).map(Country::code).toList();

        assertThat(referential.entries()).isNotEmpty().allSatisfy(entry -> {
            assertThat(entry.words()).isNotEmpty();
            assertThat(covered).containsAll(entry.countries());
        });
        assertThat(referential.reviewedOn()).isNull();
        assertThat(new ProhibitedProducts().find(List.of("Pistolet"))).hasSize(1);
        assertThat(new ProhibitedProducts().find(List.of("Robe en wax", "Bijoux en ivoire végétal")))
                .isEmpty();
    }
}
