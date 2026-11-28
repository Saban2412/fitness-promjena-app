package ba.fitnesspromjena.core.dao;

import ba.fitnesspromjena.core.exception.DuplicateEmailException;
import ba.fitnesspromjena.core.model.User;
import ba.fitnesspromjena.core.model.UserRole;
import ba.fitnesspromjena.core.model.UserStatus;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.Optional;

public final class JdbcUserDao implements UserDao {

    private static final int MYSQL_DUPLICATE_ENTRY = 1062;

    private static final String INSERT_SQL = """
            INSERT INTO users (
                role,
                first_name,
                last_name,
                email,
                email_verified_at,
                password_hash,
                status,
                blocked_until,
                block_reason
            )
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;

    private static final String SELECT_COLUMNS = """
            SELECT
                id,
                role,
                first_name,
                last_name,
                email,
                email_verified_at,
                password_hash,
                status,
                blocked_until,
                block_reason,
                created_at,
                updated_at
            FROM users
            """;

    private static final String FIND_BY_ID_SQL =
            SELECT_COLUMNS + " WHERE id = ?";

    private static final String FIND_BY_EMAIL_SQL =
            SELECT_COLUMNS + " WHERE email = ?";

    private static final String UPDATE_PROFILE_SQL = """
            UPDATE users
            SET first_name = ?,
                last_name = ?
            WHERE id = ?
            """;

    @Override
    public long insert(
            Connection connection,
            User user
    ) throws SQLException {

        try (PreparedStatement statement =
                     connection.prepareStatement(
                             INSERT_SQL,
                             Statement.RETURN_GENERATED_KEYS
                     )) {

            statement.setString(1, user.role().name());
            statement.setString(2, user.firstName());
            statement.setString(3, user.lastName());
            statement.setString(4, user.email());
            statement.setObject(5, user.emailVerifiedAt());
            statement.setString(6, user.passwordHash());
            statement.setString(7, user.status().name());
            statement.setObject(8, user.blockedUntil());
            statement.setString(9, user.blockReason());

            int affectedRows = statement.executeUpdate();

            if (affectedRows != 1) {
                throw new SQLException(
                        "Expected exactly one inserted user."
                );
            }

            try (ResultSet keys = statement.getGeneratedKeys()) {

                if (keys.next()) {
                    return keys.getLong(1);
                }

                throw new SQLException(
                        "The generated user ID was not returned."
                );
            }

        } catch (SQLException exception) {

            if (isDuplicateEmail(exception)) {
                throw new DuplicateEmailException(exception);
            }

            throw exception;
        }
    }

    @Override
    public Optional<User> findById(
            Connection connection,
            long id
    ) throws SQLException {

        try (PreparedStatement statement =
                     connection.prepareStatement(FIND_BY_ID_SQL)) {

            statement.setLong(1, id);

            try (ResultSet resultSet = statement.executeQuery()) {

                if (resultSet.next()) {
                    return Optional.of(mapRow(resultSet));
                }

                return Optional.empty();
            }
        }
    }

    @Override
    public Optional<User> findByEmail(
            Connection connection,
            String email
    ) throws SQLException {

        try (PreparedStatement statement =
                     connection.prepareStatement(FIND_BY_EMAIL_SQL)) {

            statement.setString(1, email);

            try (ResultSet resultSet = statement.executeQuery()) {

                if (resultSet.next()) {
                    return Optional.of(mapRow(resultSet));
                }

                return Optional.empty();
            }
        }
    }

    @Override
    public boolean updateProfile(
            Connection connection,
            long id,
            String firstName,
            String lastName
    ) throws SQLException {

        try (PreparedStatement statement =
                     connection.prepareStatement(UPDATE_PROFILE_SQL)) {

            statement.setString(1, firstName);
            statement.setString(2, lastName);
            statement.setLong(3, id);

            return statement.executeUpdate() == 1;
        }
    }

    private User mapRow(
            ResultSet resultSet
    ) throws SQLException {

        return new User(
                resultSet.getLong("id"),
                UserRole.valueOf(resultSet.getString("role")),
                resultSet.getString("first_name"),
                resultSet.getString("last_name"),
                resultSet.getString("email"),
                resultSet.getObject(
                        "email_verified_at",
                        LocalDateTime.class
                ),
                resultSet.getString("password_hash"),
                UserStatus.valueOf(resultSet.getString("status")),
                resultSet.getObject(
                        "blocked_until",
                        LocalDateTime.class
                ),
                resultSet.getString("block_reason"),
                resultSet.getObject(
                        "created_at",
                        LocalDateTime.class
                ),
                resultSet.getObject(
                        "updated_at",
                        LocalDateTime.class
                )
        );
    }

    private boolean isDuplicateEmail(
            SQLException exception
    ) {

        return exception.getErrorCode() == MYSQL_DUPLICATE_ENTRY
                && exception.getMessage() != null
                && exception.getMessage().contains("uq_users_email");
    }
}