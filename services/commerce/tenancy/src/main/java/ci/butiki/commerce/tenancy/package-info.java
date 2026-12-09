/**
 * Isolation des boutiques dans le service Commerce (ADR 0004), commune à tous ses modules.
 *
 * <p>Deux barrières indépendantes : le filtre Hibernate {@link ci.butiki.commerce.tenancy.ShopFilter} dans
 * l'application, et la Row-Level Security de PostgreSQL ({@code app.shop_id}, posé par
 * {@link ci.butiki.commerce.tenancy.ShopTransactionManager}). Une erreur dans l'une ne suffit pas à lire les
 * données d'une autre boutique.
 */
@FilterDef(
        name = ShopFilter.NAME,
        defaultCondition = "shop_id = :" + ShopFilter.PARAMETER,
        parameters = @ParamDef(name = ShopFilter.PARAMETER, type = UUID.class, resolver = CurrentShop.class),
        autoEnabled = true,
        applyToLoadByKey = true)
package ci.butiki.commerce.tenancy;

import java.util.UUID;
import org.hibernate.annotations.FilterDef;
import org.hibernate.annotations.ParamDef;
