package ci.butiki.commerce.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Base64;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SearchCursorTest {

    @Test
    void roundTrips() {
        var cursor = new SearchCursor(SearchSort.PRICE_ASC, -42L, UUID.randomUUID(), "ab12");

        assertThat(SearchCursor.decode(cursor.encode())).contains(cursor);
    }

    @Test
    void isUrlSafe() {
        assertThat(new SearchCursor(SearchSort.NEWEST, 1L, UUID.randomUUID(), "x").encode())
                .matches("[A-Za-z0-9_-]+");
    }

    @Test
    void refusesAnythingElse() {
        assertThat(SearchCursor.decode("n'importe quoi")).isEmpty();
        assertThat(SearchCursor.decode("")).isEmpty();
        assertThat(SearchCursor.decode(b64("relevance|1|pas-un-uuid|x"))).isEmpty();
        assertThat(SearchCursor.decode(b64("relevance|abc|" + UUID.randomUUID() + "|x")))
                .isEmpty();
        assertThat(SearchCursor.decode(b64("inconnu|1|" + UUID.randomUUID() + "|x")))
                .isEmpty();
        assertThat(SearchCursor.decode(b64("relevance|1"))).isEmpty();
    }

    private static String b64(String text) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(text.getBytes());
    }
}
