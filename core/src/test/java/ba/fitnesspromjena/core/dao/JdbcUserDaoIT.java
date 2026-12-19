package ba.fitnesspromjena.core.dao;

import ba.fitnesspromjena.core.exception.DuplicateEmailException;
import ba.fitnesspromjena.core.model.User;
import ba.fitnesspromjena.core.model.UserRole;
import ba.fitnesspromjena.core.model.UserStatus;
import ba.fitnesspromjena.core.support.MySqlIntegrationTest;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import static ba.fitnesspromjena.core.support.TestDataFactory.uniqueEmail;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JdbcUserDaoIT extends MySqlIntegrationTest {

    private final UserDao userDao = new JdbcUserDao();

    @Test
    void shouldSaveAndLoadAdmin() throws SQLException {
        assertUserRoundTrip(UserRole.ADMIN);
    }

    @Test
    void shouldSaveAndLoadTrainer() throws SQLException {
        assertUserRoundTrip(UserRole.TRAINER);
    }

    @Test
    void shouldSaveAndLoadClient() throws SQLException {
        assertUserRoundTrip(UserRole.CLIENT);
    }

    @Test
    void shouldFindUserByEmail() throws SQLException {

        try (Connection connection = dataSource.getConnection()) {

            User user = createActiveUser(UserRole.TRAINER);

            long id = userDao.insert(connection, user);

            User found = userDao
                    .findByEmail(connection, user.email())
                    .orElseThrow();

            assertEquals(id, found.id().longValue());
            assertEquals(user.email(), found.email());
            assertEquals(UserRole.TRAINER, found.role());
        }
    }

    @Test
    void shouldReturnEmptyForUnknownId() throws SQLException {

        try (Connection connection = dataSource.getConnection()) {

            assertTrue(
                    userDao.findById(connection, -1L).isEmpty()
            );
        }
    }

    @Test
    void shouldReturnEmptyForUnknownEmail() throws SQLException {

        try (Connection connection = dataSource.getConnection()) {

            assertTrue(
                    userDao.findByEmail(
                            connection,
                            uniqueEmail()
                    ).isEmpty()
            );
        }
    }

    @Test
    void shouldRejectDuplicateEmail() throws SQLException {

        try (Connection connection = dataSource.getConnection()) {

            User user = createActiveUser(UserRole.ADMIN);

            long originalId = userDao.insert(connection, user);

            assertThrows(
                    DuplicateEmailException.class,
                    () -> userDao.insert(connection, user)
            );

            User original = userDao
                    .findByEmail(connection, user.email())
                    .orElseThrow();

            assertEquals(originalId, original.id().longValue());
        }
    }

    @Test
    void shouldSavePendingClientWithoutCredentials()
            throws SQLException {

        try (Connection connection = dataSource.getConnection()) {

            User user = new User(
                    null,
                    UserRole.CLIENT,
                    "Test",
                    "Client",
                    null,
                    null,
                    null,
                    UserStatus.PENDING,
                    null,
                    null,
                    null,
                    null
            );

            long id = userDao.insert(connection, user);

            User found = userDao.findById(connection, id)
                    .orElseThrow();

            assertEquals(UserRole.CLIENT, found.role());
            assertEquals(UserStatus.PENDING, found.status());
            assertNull(found.email());
            assertNull(found.passwordHash());
        }
    }

    @Test
    void shouldRejectActiveUserWithoutPasswordHash()
            throws SQLException {

        try (Connection connection = dataSource.getConnection()) {

            User user = new User(
                    null,
                    UserRole.CLIENT,
                    "Test",
                    "Client",
                    uniqueEmail(),
                    null,
                    null,
                    UserStatus.ACTIVE,
                    null,
                    null,
                    null,
                    null
            );

            SQLException exception = assertThrows(
                    SQLException.class,
                    () -> userDao.insert(connection, user)
            );

            assertTrue(
                    exception.getMessage()
                            .contains("ck_users_activated")
            );
        }
    }

    @Test
    void shouldUpdateUserProfile() throws SQLException {

        try (Connection connection = dataSource.getConnection()) {

            User user = createActiveUser(UserRole.TRAINER);

            long id = userDao.insert(connection, user);

            boolean updated = userDao.updateProfile(
                    connection,
                    id,
                    "Novo",
                    "Prezime"
            );

            assertTrue(updated);

            User found = userDao.findById(connection, id)
                    .orElseThrow();

            assertEquals("Novo", found.firstName());
            assertEquals("Prezime", found.lastName());
            assertEquals(user.email(), found.email());
            assertEquals(user.role(), found.role());
        }
    }

    @Test
    void shouldReturnFalseWhenUpdatingUnknownUser()
            throws SQLException {

        try (Connection connection = dataSource.getConnection()) {

            boolean updated = userDao.updateProfile(
                    connection,
                    -1L,
                    "Test",
                    "User"
            );

            assertFalse(updated);
        }
    }

    @Test
    void shouldRollbackInsertedUser() throws SQLException {

        User user = createActiveUser(UserRole.CLIENT);

        try (Connection connection = dataSource.getConnection()) {

            connection.setAutoCommit(false);

            try {
                userDao.insert(connection, user);

                assertTrue(
                        userDao.findByEmail(
                                connection,
                                user.email()
                        ).isPresent()
                );
            } finally {
                connection.rollback();
            }
        }

        try (Connection connection = dataSource.getConnection()) {

            assertTrue(
                    userDao.findByEmail(
                            connection,
                            user.email()
                    ).isEmpty()
            );
        }
    }

    @Test
    void shouldKeepProvidedConnectionOpen()
            throws SQLException {

        try (Connection connection = dataSource.getConnection()) {

            User user = createActiveUser(UserRole.ADMIN);

            long id = userDao.insert(connection, user);

            assertFalse(connection.isClosed());

            userDao.findById(connection, id);

            assertFalse(connection.isClosed());
        }
    }

    @Test
    void shouldPreserveBlockedAccountDetails()
            throws SQLException {

        LocalDateTime blockedUntil =
                LocalDateTime.of(2030, 1, 15, 12, 30);

        User user = new User(
                null,
                UserRole.CLIENT,
                "Blocked",
                "Client",
                uniqueEmail(),
                null,
                "test-only-hash",
                UserStatus.BLOCKED,
                blockedUntil,
                "Test block reason",
                null,
                null
        );

        try (Connection connection = dataSource.getConnection()) {

            long id = userDao.insert(connection, user);

            User found = userDao.findById(connection, id)
                    .orElseThrow();

            assertEquals(UserStatus.BLOCKED, found.status());
            assertEquals(blockedUntil, found.blockedUntil());
            assertEquals("Test block reason", found.blockReason());
        }
    }

    private void assertUserRoundTrip(
            UserRole role
    ) throws SQLException {

        try (Connection connection = dataSource.getConnection()) {

            User user = createActiveUser(role);

            long id = userDao.insert(connection, user);

            assertTrue(id > 0);

            User found = userDao.findById(connection, id)
                    .orElseThrow();

            assertEquals(id, found.id().longValue());
            assertEquals(user.role(), found.role());
            assertEquals(user.firstName(), found.firstName());
            assertEquals(user.lastName(), found.lastName());
            assertEquals(user.email(), found.email());
            assertEquals(user.passwordHash(), found.passwordHash());
            assertEquals(user.status(), found.status());

            assertNotNull(found.createdAt());
            assertNotNull(found.updatedAt());
        }
    }

    private User createActiveUser(UserRole role) {

        return new User(
                null,
                role,
                "Test",
                "User",
                uniqueEmail(),
                null,
                "test-only-hash",
                UserStatus.ACTIVE,
                null,
                null,
                null,
                null
        );
    }

}