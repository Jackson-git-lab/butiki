package ci.butiki.commerce.tenancy;

/**
 * Filtre Hibernate « boutique courante », déclaré dans {@code package-info.java}.
 *
 * <p>Une entité de boutique l'active avec {@code @Filter(name = ShopFilter.NAME)} : chaque requête (JPQL,
 * critères, {@code find} par clé) reçoit alors {@code shop_id = :shopId}, sans rien écrire dans les
 * repositories. Le filtre est actif dans toutes les sessions ; la valeur vient de {@link CurrentShop}.
 */
public final class ShopFilter {

    public static final String NAME = "shop";
    public static final String PARAMETER = "shopId";

    private ShopFilter() {}
}
