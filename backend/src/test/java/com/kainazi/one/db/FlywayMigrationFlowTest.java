package com.kainazi.one.db;

import static org.assertj.core.api.Assertions.assertThat;

import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

/**
 * Confirms Flyway can initialize a fresh MySQL 8.4 database through the latest migration.
 */
@SpringBootTest
@Testcontainers
class FlywayMigrationFlowTest {

    @Container
    @ServiceConnection
    static MySQLContainer mysql = new MySQLContainer("mysql:8.4");

    @Autowired
    private DataSource dataSource;

    @Autowired
    private Flyway flyway;

    @Test
    void appliesAllMigrationsOnFreshDatabase() {
        assertThat(flyway.info().current()).isNotNull();
        assertThat(flyway.info().current().getVersion().getVersion()).isEqualTo("21");

        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        Integer migrationCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM flyway_schema_history WHERE success = 1", Integer.class);
        assertThat(migrationCount).isEqualTo(21);

        Integer orderItemsIndex = jdbc.queryForObject(
                """
                SELECT COUNT(DISTINCT index_name) FROM information_schema.statistics
                WHERE table_schema = DATABASE()
                  AND table_name = 'order_items'
                  AND index_name = 'idx_order_items_tenant_warehouse'
                """,
                Integer.class);
        assertThat(orderItemsIndex).isEqualTo(1);

        Integer reservationRefIndex = jdbc.queryForObject(
                """
                SELECT COUNT(DISTINCT index_name) FROM information_schema.statistics
                WHERE table_schema = DATABASE()
                  AND table_name = 'inventory_reservations'
                  AND index_name = 'idx_inventory_reservations_tenant_ref_status'
                """,
                Integer.class);
        assertThat(reservationRefIndex).isEqualTo(1);
    }
}
