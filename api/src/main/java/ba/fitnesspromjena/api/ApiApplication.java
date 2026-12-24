package ba.fitnesspromjena.api;

import ba.fitnesspromjena.core.config.DataSourceFactory;
import ba.fitnesspromjena.core.config.DatabaseConfig;
import ba.fitnesspromjena.core.dao.JdbcUserDao;
import ba.fitnesspromjena.core.service.AccountService;
import ba.fitnesspromjena.core.util.TransactionManager;
import com.zaxxer.hikari.HikariDataSource;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;

@SpringBootApplication
public class ApiApplication {
    public static void main(String[] args) {
        SpringApplication.run(ApiApplication.class, args);
    }

    @Bean(destroyMethod = "close")
    HikariDataSource source(Environment env) {
        return DataSourceFactory.create(new DatabaseConfig(env.getRequiredProperty("FP_DB_URL"),
                env.getRequiredProperty("FP_DB_USERNAME"), env.getRequiredProperty("FP_DB_PASSWORD")));
    }

    @Bean TransactionManager transactions(HikariDataSource source) { return new TransactionManager(source); }
    @Bean JdbcUserDao users() { return new JdbcUserDao(); }
    @Bean AccountService accounts(TransactionManager tx, JdbcUserDao users) { return new AccountService(tx, users); }
}
