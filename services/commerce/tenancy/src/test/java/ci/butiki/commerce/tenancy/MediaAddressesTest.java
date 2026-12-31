package ci.butiki.commerce.tenancy;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class MediaAddressesTest {

    private final UUID shop = UUID.randomUUID();
    private final UUID media = UUID.randomUUID();
    private final MediaAddresses addresses = new MediaAddresses("https://media.butiki.test/");
    private final String own = "https://media.butiki.test/shops/" + shop + "/media/" + media + "/v1/320.webp";

    @Test
    void acceptsTheShopMediaOnly() {
        assertThat(addresses.isShopMedia(own, shop)).isTrue();
        assertThat(addresses.isShopMedia(own, shop, media)).isTrue();
        assertThat(addresses.isShopMedia(own, UUID.randomUUID())).isFalse();
        assertThat(addresses.isShopMedia(own, shop, UUID.randomUUID())).isFalse();
        assertThat(addresses.isShopMedia(null, shop)).isFalse();
        assertThat(addresses.isShopMedia(own.replace(".test/", ".test.evil/"), shop))
                .isFalse();
        assertThat(addresses.isShopMedia(own + "?x=1", shop)).isFalse();
        assertThat(addresses.isShopMedia("https://media.butiki.test/shops/" + shop + "/media/../../secret", shop))
                .isFalse();
    }
}
