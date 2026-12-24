package ci.butiki.payments.account;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Sans Row-Level Security, c'est le filtre de chaque requête qui isole les boutiques. */
class MerchantAccountStoreTest {

    /** Tâches transversales, assumées comme telles. */
    private static final Set<String> ALL_SHOPS = Set.of("DUE_FOR_CHECK", "WITH_STORE");

    @Test
    void everyQueryIsBoundToAShop() throws Exception {
        int checked = 0;
        for (Field field : MerchantAccountStore.class.getDeclaredFields()) {
            if (!Modifier.isStatic(field.getModifiers()) || field.getType() != String.class) {
                continue;
            }
            String sql = (String) field.get(null);
            if (!sql.contains(" payments.") || ALL_SHOPS.contains(field.getName())) {
                continue;
            }
            checked++;
            if (sql.stripLeading().startsWith("insert")) {
                assertThat(sql).as(field.getName()).contains("shop_id");
            } else {
                assertThat(sql).as(field.getName()).contains("where shop_id = ?");
            }
        }
        assertThat(checked).isEqualTo(8);
    }
}
