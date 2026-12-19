package ba.fitnesspromjena.core.service;

import ba.fitnesspromjena.core.dao.JdbcBackupDao;
import ba.fitnesspromjena.core.dao.UserDao;
import ba.fitnesspromjena.core.model.UserRole;
import ba.fitnesspromjena.core.util.TransactionManager;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.SQLException;
import java.time.Instant;
import java.util.UUID;

public final class BackupService {
    @FunctionalInterface
    interface Exporter {
        void export(String catalog, Path output) throws IOException;
    }

    // Only safe, predefined messages cross the boundary into the desktop UI.
    public static final class Failure extends IOException {
        Failure(String message) { super(message); }
    }

    private final TransactionManager transactions;
    private final UserDao users;
    private final AccountService accounts;
    private final Path directory;
    private final Exporter exporter;
    private final JdbcBackupDao log = new JdbcBackupDao();

    public BackupService(TransactionManager tx, UserDao users, AccountService accounts, String jdbcUrl) {
        this(tx, users, accounts, Path.of(System.getProperty("user.home"), "FitnessPromjena", "backups"),
                new MySqlDump(jdbcUrl));
    }

    BackupService(TransactionManager tx, UserDao users, AccountService accounts, Path directory, Exporter exporter) {
        this.transactions = tx;
        this.users = users;
        this.accounts = accounts;
        this.directory = directory.toAbsolutePath();
        this.exporter = exporter;
    }

    private record Source(String catalog, java.util.Set<String> tables) {}

    private static void verify(Path part, Source source) throws IOException {
        var missing = new java.util.HashSet<>(source.tables());
        boolean complete = false;
        try (var reader = Files.newBufferedReader(part)) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.startsWith("CREATE TABLE `")) {
                    int end = line.indexOf('`', 14);
                    if (end > 14) missing.remove(line.substring(14, end));
                }
                if (!line.isBlank()) complete = line.startsWith("-- Dump completed on ");
            }
        }
        if (source.tables().isEmpty() || !missing.isEmpty() || !complete) {
            throw new Failure("SQL kopija je nepotpuna. Provjerite dozvole za sve tabele.");
        }
    }

    public Path run(AuthenticatedUser actor) throws SQLException, Failure {
        long id = AccessPolicy.require(actor, AccessPolicy.Action.RUN_BACKUP).id();
        Source source = transactions.execute(c -> {
            users.findById(c, id).filter(user -> user.role() == UserRole.ADMIN)
                    .filter(accounts::canSignIn).orElseThrow(AccessPolicy.AccessDeniedException::new);
            String catalog = c.getCatalog();
            return new Source(catalog, log.tables(c, catalog));
        });
        String name = "FP-" + Instant.now().toString().replace(':', '-') + "-" + UUID.randomUUID() + ".sql";
        Path target = directory.resolve(name);
        Path part = null;
        long size;
        try {
            Files.createDirectories(directory);
            part = Files.createTempFile(directory, "FP-", ".part");
            exporter.export(source.catalog(), part);
            size = Files.size(part);
            if (size == 0) throw new Failure("MySQL je vratio praznu kopiju.");
            verify(part, source);
            Files.move(part, target, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException | RuntimeException problem) {
            Failure error = problem instanceof Failure f ? f :
                    new Failure("Backup nije uspio. Provjerite mysqldump i prava pisanja u direktorij.");
            if (part != null) {
                try { Files.deleteIfExists(part); }
                catch (IOException cleanup) {
                    error = new Failure("Izvoz nije uspio. Uklonite preostalu .part datoteku iz direktorija kopija.");
                }
            }
            try { record(id, name, null, error.getMessage()); }
            catch (SQLException audit) {
                throw new Failure("Backup nije uspio. Nije moguće upisati ni evidenciju u bazu.");
            }
            throw error;
        }
        // A committed file cannot be rolled back by JDBC. Preserve it if audit logging fails.
        try { record(id, name, size, null); }
        catch (SQLException audit) {
            throw new Failure("Kopija je sačuvana, ali evidencija nije upisana. Lokacija kopije je " + target);
        }
        return target;
    }

    private void record(long id, String name, Long size, String failure) throws SQLException {
        transactions.execute(c -> {
            log.record(c, id, name, size, failure);
            return null;
        });
    }
}
