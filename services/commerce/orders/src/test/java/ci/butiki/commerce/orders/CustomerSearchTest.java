package ci.butiki.commerce.orders;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CustomerSearchTest {

    @Test
    void noQueryMatchesEveryone() {
        assertThat(CustomerSearch.of(null)).isEqualTo(new CustomerSearch("%", "%"));
        assertThat(CustomerSearch.of("   ")).isEqualTo(new CustomerSearch("%", "%"));
    }

    @Test
    void theTextIsLowercasedAndTheNumberLosesItsSeparators() {
        CustomerSearch search = CustomerSearch.of(" Awa 07 12-34 ");

        assertThat(search.pattern()).isEqualTo("%awa 07 12-34%");
        assertThat(search.phonePattern()).isEqualTo("%Awa071234%");
    }

    @Test
    void wildcardsOfTheQueryAreLiteral() {
        CustomerSearch search = CustomerSearch.of("100%_!");

        assertThat(search.pattern()).isEqualTo("%100!%!_!!%");
    }

    @Test
    void aVeryLongQueryIsCut() {
        assertThat(CustomerSearch.of("a".repeat(500)).pattern()).hasSize(102);
    }
}
