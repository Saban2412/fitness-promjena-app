package ba.fitnesspromjena.core.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

final class MySqlDump implements BackupService.Exporter {
    private static final Pattern LOCAL = Pattern.compile(
            "^jdbc:mysql://(localhost|127[.]0[.]0[.]1)(?::([0-9]{1,5}))?/([a-zA-Z0-9_]{1,64})(?:[?].*)?$");
    static final List<String> OPTIONS = List.of("--single-transaction", "--quick",
            "--skip-lock-tables", "--no-tablespaces", "--set-gtid-purged=OFF",
            "--hex-blob", "--default-character-set=utf8mb4", "--skip-add-drop-table",
            "--skip-add-locks", "--skip-disable-keys", "--skip-triggers");

    private final String url;

    MySqlDump(String url) { this.url = url; }

    ProcessBuilder command(String executable, String catalog, Path output) throws BackupService.Failure {
        var match = LOCAL.matcher(url);
        if (!match.matches() || !match.group(3).equals(catalog)) {
            throw new BackupService.Failure("Provjerite lokalni FP_DB_URL i naziv baze.");
        }
        String port = match.group(2) == null ? "3306" : match.group(2);
        if (Integer.parseInt(port) < 1 || Integer.parseInt(port) > 65535) {
            throw new BackupService.Failure("Provjerite MySQL port.");
        }
        var args = new ArrayList<>(List.of(executable, "--no-defaults", "--login-path=fp_backup",
                "--protocol=TCP", "--host=" + match.group(1), "--port=" + port, "--user=fitness_backup"));
        args.addAll(OPTIONS);
        args.add("--result-file=" + output);
        args.add(catalog);
        var builder = new ProcessBuilder(args);
        builder.environment().keySet().removeIf(k -> k.toUpperCase(java.util.Locale.ROOT).startsWith("FP_")
                || k.equalsIgnoreCase("MYSQL_PWD") || k.equalsIgnoreCase("MYSQL_TEST_LOGIN_FILE"));
        return builder.redirectError(ProcessBuilder.Redirect.DISCARD)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD);
    }

    @Override public void export(String catalog, Path output) throws IOException {
        String exe = System.getenv("FP_MYSQLDUMP");
        if (exe == null || exe.isBlank() || !Path.of(exe).isAbsolute()
                || !Files.isRegularFile(Path.of(exe)) || !Files.isExecutable(Path.of(exe))) {
            throw new BackupService.Failure("Postavite FP_MYSQLDUMP na punu putanju do mysqldump.");
        }
        var process = command(exe, catalog, output).start();
        try {
            process.getOutputStream().close();
            if (!process.waitFor(5, TimeUnit.MINUTES)) {
                throw new BackupService.Failure("Backup je prekoračio pet minuta.");
            }
            if (process.exitValue() != 0) {
                throw new BackupService.Failure("Izvoz nije uspio (" + process.exitValue()
                        + "). Provjerite fp_backup, privilegije i slobodan prostor.");
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new BackupService.Failure("Backup je prekinut.");
        } finally {
            if (process.isAlive()) process.destroyForcibly().onExit().join();
        }
    }
}
