package ci.butiki.commerce.vitrine;

import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import ci.butiki.commerce.catalog.ProductChanged;
import ci.butiki.commerce.shop.ShopChanged;
import ci.butiki.commerce.tenancy.ShopDirectory;
import java.net.URI;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class VitrineRevalidationTest {

    private final UUID shopId = UUID.randomUUID();

    private final ShopDirectory directory = new ShopDirectory() {
        @Override
        public Optional<UUID> publishedShopId(String slug) {
            return Optional.empty();
        }

        @Override
        public Optional<String> slugOf(UUID id) {
            return id.equals(shopId) ? Optional.of("chez-awa") : Optional.empty();
        }
    };

    @Test
    void tellsTheVitrineWhichShopChanged() {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("http://vitrine:3000/api/revalidate"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("X-Revalidate-Token", "secret"))
                .andExpect(content().json("{\"slug\":\"chez-awa\"}"))
                .andRespond(withSuccess());
        server.expect(requestTo("http://vitrine:3000/api/revalidate")).andRespond(withServerError());
        var revalidation = new VitrineRevalidation(
                new VitrineProperties(URI.create("http://vitrine:3000"), "secret"), directory, builder, Runnable::run);

        revalidation.on(new ProductChanged(shopId, UUID.randomUUID()));
        revalidation.on(new ShopChanged(shopId));
        revalidation.on(new ShopChanged(UUID.randomUUID()));

        server.verify();
    }

    @Test
    void doesNothingWithoutAVitrineAddress() {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var revalidation =
                new VitrineRevalidation(new VitrineProperties(null, "secret"), directory, builder, Runnable::run);

        revalidation.on(new ShopChanged(shopId));

        server.verify();
    }
}
