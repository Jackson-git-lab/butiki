package ci.butiki.commerce;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Duration;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Les commandes déjà enregistrées reçoivent leur montant à payer, malgré la Row-Level Security. */
class OrderFeesMigrationTest {

    @Test
    void existingOrdersArePaidWithoutFees() throws Exception {
        try (var postgres = new PostgreSQLContainer("postgres:16-alpine")
                .withInitScript("postgres/utilisateur-application.sql")
                .withStartupTimeout(Duration.ofMinutes(3))) {
            postgres.start();
            var owner = new DriverManagerDataSource(postgres.getJdbcUrl(), "commerce", "commerce");
            var flyway = Flyway.configure()
                    .dataSource(owner)
                    .schemas("orders")
                    .defaultSchema("orders")
                    .createSchemas(true)
                    .locations("classpath:db/migration/orders");
            flyway.target("8").load().migrate();
            UUID shop = UUID.randomUUID();
            try (Connection connection = owner.getConnection();
                    Statement sql = connection.createStatement()) {
                sql.execute("set app.shop_id = '" + shop + "'");
                sql.execute("""
                        insert into orders.orders (shop_id, id, number, status, payment_method, customer_phone,
                            subtotal_amount, delivery_amount, total_amount, currency)
                        values ('%s', '%s', '1001', 'DELIVERED', 'CASH_ON_DELIVERY', '+2250700000001',
                            10000, 1500, 11500, 'XOF')
                        """.formatted(shop, UUID.randomUUID()));
            }

            flyway.target("latest").load().migrate();

            try (Connection connection = owner.getConnection();
                    Statement sql = connection.createStatement()) {
                sql.execute("set app.shop_id = '" + shop + "'");
                try (ResultSet row = sql.executeQuery("select payable_amount, payment_fee_amount from orders.orders")) {
                    assertThat(row.next()).isTrue();
                    assertThat(row.getLong(1)).isEqualTo(11_500);
                    assertThat(row.getLong(2)).isZero();
                }
                sql.execute("reset app.shop_id");
                try (ResultSet count = sql.executeQuery("select count(*) from orders.orders")) {
                    assertThat(count.next()).isTrue();
                    assertThat(count.getLong(1))
                            .as("Row-Level Security rétablie")
                            .isZero();
                }
            }
        }
    }
}
