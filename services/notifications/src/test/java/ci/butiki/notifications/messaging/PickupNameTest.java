package ci.butiki.notifications.messaging;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PickupNameTest {

    @Test
    void aLongPickupPointNameIsShortened() {
        assertThat(OrderStatusConsumer.shortened("Marché d'Adjamé")).isEqualTo("Marché d'Adjamé");
        assertThat(OrderStatusConsumer.shortened("Station Total du grand carrefour de Koumassi"))
                .isEqualTo("Station Total du gran...")
                .hasSize(24);
    }
}
