package ci.butiki.payments.refund;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Sans Row-Level Security, c'est le filtre de chaque requête qui isole les boutiques. */
class RefundStoreTest {

    /** Tâche transversale, assumée comme telle. */
    private static final Set<String> ALL_SHOPS = Set.of("CLAIM_DUE");

    @Test
    void everyQueryIsBoundToAShop() throws Exception {
        int checked = 0;
        for (Field field : RefundStore.class.getDeclaredFields()) {
            if (!Modifier.isStatic(field.getModifiers()) || field.getType() != String.class) {
                continue;
            }
            String sql = (String) field.get(null);
            if (!sql.contains(" payments.") || ALL_SHOPS.contains(field.getName())) {
                continue;
            }
            checked++;
            assertThat(sql).as(field.getName()).contains("where shop_id = ?");
        }
        assertThat(checked).isEqualTo(18);
    }

    @Test
    void theAmountCanNeverExceedThePricePaid() {
        assertThat(RefundStore.INSERT).contains("merchant_amount >= ?");
    }
}
