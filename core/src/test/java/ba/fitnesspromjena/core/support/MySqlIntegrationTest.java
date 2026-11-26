package ba.fitnesspromjena.core.support;

import ba.fitnesspromjena.core.config.DatabaseConfig;
import ba.fitnesspromjena.core.config.DataSourceFactory;
import ba.fitnesspromjena.core.util.TransactionManager;

import com.zaxxer.hikari.HikariDataSource;

import org.flywaydb.core.Flyway;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;

import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

@Testcontainers
public abstract class MySqlIntegrationTest {

    @Container
    protected static final MySQLContainer MYSQL =
            new MySQLContainer("mysql:8.0.45")
                    .withDatabaseName("fitness_promjena_test")
                    .withUsername("fitness_test")
                    .withPassword("test_password");

    protected static HikariDataSource dataSource;

    protected static TransactionManager transactionManager;

    @BeforeAll
    static void initializeDatabase() {

        DatabaseConfig config = new DatabaseConfig(
                MYSQL.getJdbcUrl(),
                MYSQL.getUsername(),
                MYSQL.getPassword()
        );

        dataSource = DataSourceFactory.create(config);

        Flyway flyway = Flyway.configure()
                .dataSource(dataSource)
                .locations("classpath:db/migration")
                .load();

        flyway.migrate();

        transactionManager = new TransactionManager(dataSource);
    }

    @AfterAll
    static void closeDatabase() {

        if (dataSource != null) {
            dataSource.close();
        }
    }
}