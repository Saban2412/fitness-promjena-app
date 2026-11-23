package ba.fitnesspromjena.core.config;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;

public final class DataSourceFactory {

    private DataSourceFactory() {
    }

    public static HikariDataSource create(
            DatabaseConfig databaseConfig
    ) {
        HikariConfig config = new HikariConfig();

        config.setJdbcUrl(databaseConfig.getUrl());
        config.setUsername(databaseConfig.getUsername());
        config.setPassword(databaseConfig.getPassword());

        config.setPoolName("FitnessPromjenaPool");

        config.setMaximumPoolSize(5);
        config.setMinimumIdle(1);

        config.setConnectionTimeout(10_000);
        config.setValidationTimeout(5_000);

        config.setAutoCommit(true);

        config.addDataSourceProperty(
                "connectionTimeZone", "UTC"
        );

        config.addDataSourceProperty(
                "forceConnectionTimeZoneToSession", "true"
        );

        return new HikariDataSource(config);
    }
}