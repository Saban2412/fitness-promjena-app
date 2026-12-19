package ba.fitnesspromjena.core.service;

import ba.fitnesspromjena.core.dao.JdbcUserDao;
import ba.fitnesspromjena.core.model.UserRole;
import ba.fitnesspromjena.core.support.MySqlIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import static ba.fitnesspromjena.core.support.TestDataFactory.uniqueEmail;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

class BackupServiceIT extends MySqlIntegrationTest {
    @TempDir Path folder;
    private final JdbcUserDao users = new JdbcUserDao();
    private AccountService accounts;
    private AuthenticatedUser admin;

    @BeforeEach void prepare() throws SQLException {
        accounts = new AccountService(transactionManager, users);
        admin = actor(UserRole.ADMIN);
    }

    private AuthenticatedUser actor(UserRole role) throws SQLException {
        long id = accounts.createAccount(role, "Test", "Backup", uniqueEmail(),
                "For tests only 2026!");
        return new AuthenticatedUser(id, role);
    }

    private BackupService service(BackupService.Exporter exporter) {
        return new BackupService(transactionManager, users, accounts, folder, exporter);
    }

    private void checkLog(String status, Path file) throws Exception {
        try (var c = dataSource.getConnection();
             var q = c.prepareStatement("SELECT status,file_name,size_bytes,note FROM backups WHERE created_by=?")) {
            q.setLong(1, admin.id());
            try (var rows = q.executeQuery()) {
                assertTrue(rows.next());
                assertEquals(status, rows.getString(1));
                if (file == null) {
                    assertNull(rows.getObject(3));
                    assertFalse(rows.getString(4).contains("PRIVATE"));
                } else {
                    assertEquals(file.getFileName().toString(), rows.getString(2));
                    assertEquals(Files.size(file), rows.getLong(3));
                }
                assertFalse(rows.next());
            }
        }
    }

    @Test void rejectsInvalidActorsBeforeExport() throws Exception {
        var backup = service((catalog, file) -> fail("Unauthorized export"));
        var trainer = actor(UserRole.TRAINER);
        assertThrows(AccessPolicy.AuthenticationRequiredException.class, () -> backup.run(null));
        assertThrows(AccessPolicy.AccessDeniedException.class, () -> backup.run(trainer));
        assertThrows(AccessPolicy.AccessDeniedException.class,
                () -> backup.run(new AuthenticatedUser(trainer.id(), UserRole.ADMIN)));
        assertThrows(AccessPolicy.AccessDeniedException.class,
                () -> backup.run(new AuthenticatedUser(admin.id(), UserRole.CLIENT)));
        try (var c = dataSource.getConnection();
             var q = c.prepareStatement("UPDATE users SET status='BLOCKED' WHERE id=?")) {
            q.setLong(1, admin.id());
            q.executeUpdate();
        }
        assertThrows(AccessPolicy.AccessDeniedException.class, () -> backup.run(admin));
    }

    @Test void failedExportIsLoggedAndPartialFileRemoved() throws Exception {
        var backup = service((catalog, file) -> {
            Files.writeString(file, "PRIVATE");
            throw new IOException("PRIVATE");
        });
        var failure = assertThrows(BackupService.Failure.class, () -> backup.run(admin));
        assertFalse(failure.getMessage().contains("PRIVATE"));
        try (var files = Files.list(folder)) { assertEquals(0, files.count()); }
        checkLog("FAILED", null);
    }

    @Test void emptyOutputCannotSucceed() throws Exception {
        assertThrows(BackupService.Failure.class, () -> service((db, file) -> {}).run(admin));
        checkLog("FAILED", null);
    }

    @Test void partialSchemaCannotSucceed() throws Exception {
        var backup = service((db, file) -> Files.writeString(file, "-- Dump completed on 2030-01-01\n"));
        assertThrows(BackupService.Failure.class, () -> backup.run(admin));
        checkLog("FAILED", null);
    }

    @Test void exportsAndRestoresOnlyInDisposableContainer() throws Exception {
        // Fixed commands run only in this test class's isolated MySQL container.
        var backup = service((catalog, file) -> {
            try {
                assertEquals("fitness_promjena_test", catalog);
                String options = String.join(" ", MySqlDump.OPTIONS);
                var dump = MYSQL.execInContainer("sh", "-c",
                        "MYSQL_PWD=\"$MYSQL_PASSWORD\" mysqldump --no-defaults -u\"$MYSQL_USER\" "
                        + options + " --result-file=/tmp/fp19.sql fitness_promjena_test");
                assertEquals(0, dump.getExitCode(), dump.getStderr());
                MYSQL.copyFileFromContainer("/tmp/fp19.sql", file.toString());
            } catch (InterruptedException stopped) {
                Thread.currentThread().interrupt();
                throw new IOException(stopped);
            }
        });
        Path result = backup.run(admin);
        assertTrue(Files.isRegularFile(result));
        checkLog("SUCCESS", result);
        MYSQL.copyFileToContainer(org.testcontainers.utility.MountableFile.forHostPath(result),
                "/tmp/fp19-verified.sql");
        var restore = MYSQL.execInContainer("sh", "-c", """
                export MYSQL_PWD="$MYSQL_ROOT_PASSWORD"
                mysql -uroot -e 'CREATE DATABASE fp19_restore CHARACTER SET utf8mb4' &&
                mysql -uroot fp19_restore < /tmp/fp19-verified.sql &&
                mysql -uroot -N -B fp19_restore -e 'SELECT COUNT(*) FROM users WHERE id=%d AND role="ADMIN"'
                """.formatted(admin.id()));
        assertEquals(0, restore.getExitCode(), restore.getStderr());
        assertEquals("1", restore.getStdout().strip());
    }
}
