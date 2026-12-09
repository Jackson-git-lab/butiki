package ci.butiki.commerce.tenancy;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import java.sql.PreparedStatement;
import java.util.UUID;
import org.hibernate.Session;
import org.springframework.orm.jpa.EntityManagerFactoryUtils;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.transaction.TransactionDefinition;

/**
 * Transactions JPA qui transmettent la boutique courante à PostgreSQL.
 *
 * <p>Au début de chaque transaction : {@code set_config('app.shop_id', …, true)}. Le dernier argument limite le
 * réglage à la transaction : la connexion revient propre dans le pool. Les politiques Row-Level Security le
 * lisent ; sans boutique courante, rien n'est posé et elles ne laissent passer aucune ligne.
 */
public class ShopTransactionManager extends JpaTransactionManager {

    public ShopTransactionManager(EntityManagerFactory entityManagerFactory) {
        super(entityManagerFactory);
    }

    @Override
    protected void doBegin(Object transaction, TransactionDefinition definition) {
        super.doBegin(transaction, definition);
        UUID shopId = ShopContext.current().orElse(null);
        if (shopId == null) {
            return;
        }
        EntityManager em = EntityManagerFactoryUtils.getTransactionalEntityManager(obtainEntityManagerFactory());
        em.unwrap(Session.class).doWork(connection -> {
            try (PreparedStatement statement =
                    connection.prepareStatement("select set_config('app.shop_id', ?, true)")) {
                statement.setString(1, shopId.toString());
                statement.execute();
            }
        });
    }
}
