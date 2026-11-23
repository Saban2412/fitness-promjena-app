package ba.fitnesspromjena.core.util;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Objects;

public final class TransactionManager {

    private final DataSource dataSource;

    public TransactionManager(DataSource dataSource) {
        this.dataSource = Objects.requireNonNull(dataSource);
    }

    @FunctionalInterface
    public interface TransactionWork<T> {

        T execute(Connection connection) throws SQLException;
    }

    public <T> T execute(
            TransactionWork<T> work
    ) throws SQLException {

        Objects.requireNonNull(work);

        try (Connection connection = dataSource.getConnection()) {

            connection.setAutoCommit(false);

            try {
                T result = work.execute(connection);

                connection.commit();

                return result;

            } catch (SQLException | RuntimeException | Error exception) {

                try {
                    connection.rollback();

                } catch (SQLException rollbackException) {
                    exception.addSuppressed(rollbackException);
                }

                throw exception;
            }
        }
    }
}