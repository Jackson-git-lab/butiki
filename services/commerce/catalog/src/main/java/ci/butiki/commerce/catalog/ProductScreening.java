package ci.butiki.commerce.catalog;

import ci.butiki.commerce.tenancy.Ids;
import ci.butiki.commerce.tenancy.ShopCountries;
import java.util.ArrayList;
import java.util.List;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Cherche les mots des produits interdits dans un produit mis en vente et ouvre un signalement à vérifier. La vente
 * n'est pas bloquée : un faux positif ne doit rien coûter au commerçant. Un même mot n'est signalé qu'une fois par
 * produit, même après un classement sans suite.
 */
@Component
class ProductScreening {

    private final ProductRepository products;
    private final ProhibitedProducts prohibited;
    private final ShopCountries countries;
    private final JdbcTemplate jdbc;

    ProductScreening(
            ProductRepository products, ProhibitedProducts prohibited, ShopCountries countries, JdbcTemplate jdbc) {
        this.products = products;
        this.prohibited = prohibited;
        this.countries = countries;
        this.jdbc = jdbc;
    }

    /** Dans la transaction du changement. */
    @EventListener
    void on(ProductChanged event) {
        products.findById(new ShopScopedId(event.shopId(), event.productId()))
                .filter(product -> product.getStatus() == ProductStatus.ACTIVE)
                .ifPresent(this::screen);
    }

    private void screen(Product product) {
        List<String> texts = new ArrayList<>();
        texts.add(product.getName());
        texts.add(product.getDescription());
        texts.addAll(product.getAttributes().values());
        product.getVariants()
                .forEach(variant -> texts.addAll(variant.getOptions().values()));
        var matches = prohibited.find(texts);
        if (matches.isEmpty()) {
            return;
        }
        // Le pays n'est lu que si un mot trouvé ne vaut pas partout.
        String country = matches.stream().allMatch(m -> m.countries().isEmpty())
                ? null
                : countries.of(product.getShopId()).code();
        matches.stream()
                .filter(match -> match.appliesIn(country))
                .forEach(match -> jdbc.update("""
                        insert into catalog.product_reports (shop_id, id, product_id, reason, source, matched_word)
                        values (?, ?, ?, 'PROHIBITED', 'AUTO', ?)
                        on conflict (shop_id, product_id, matched_word) where source = 'AUTO' do nothing
                        """, product.getShopId(), Ids.next(), product.getId(), match.word()));
    }
}
