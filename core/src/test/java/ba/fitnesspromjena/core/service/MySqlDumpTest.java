package ba.fitnesspromjena.core.service;

import org.junit.jupiter.api.Test;
import java.nio.file.Path;
import java.util.Locale;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MySqlDumpTest {
    private final Path file = Path.of("folder with spaces", "test.part");

    @Test void commandUsesOneCatalogAndDoesNotForwardSecrets() throws Exception {
        var builder = new MySqlDump("jdbc:mysql://localhost:3310/fitness_test?password=private")
                .command("mysqldump", "fitness_test", file);
        var args = builder.command();
        assertEquals("fitness_test", args.getLast());
        assertEquals("--no-defaults", args.get(1));
        assertTrue(args.contains("--login-path=fp_backup"));
        assertTrue(args.contains("--result-file=" + file));
        assertTrue(args.contains("--port=3310"));
        assertTrue(args.contains("--single-transaction"));
        assertFalse(args.contains("--databases"));
        assertFalse(args.contains("--all-databases"));
        assertFalse(args.toString().contains("private"));
        assertFalse(builder.environment().keySet().stream()
                .anyMatch(k -> k.toUpperCase(Locale.ROOT).startsWith("FP_") || k.equalsIgnoreCase("MYSQL_PWD")));
    }

    @Test void rejectsOtherCatalogRemoteHostsAndOptions() {
        for (String url : new String[]{"localhost/other", "remote/db", "localhost:0/db",
                "localhost:65536/db", "localhost/--all-databases", "localhost/db/more"}) {
            var dump = new MySqlDump("jdbc:mysql://" + url);
            assertThrows(BackupService.Failure.class, () -> dump.command("mysqldump", "db", file));
        }
    }

    @Test void loopbackDefaultsTo3306() throws Exception {
        var dump = new MySqlDump("jdbc:mysql://127.0.0.1/db");
        assertTrue(dump.command("mysqldump", "db", file).command().contains("--port=3306"));
    }
}
