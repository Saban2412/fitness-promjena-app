package ba.fitnesspromjena.core.config;

public final class DatabaseConfig {

    private final String url;
    private final String username;
    private final String password;

    public DatabaseConfig(
            String url,
            String username,
            String password
    ) {
        this.url = requireValue(url, "Database URL");
        this.username = requireValue(username, "Database username");
        this.password = requireValue(password, "Database password");
    }

    public static DatabaseConfig fromEnvironment() {
        return new DatabaseConfig(
                System.getenv("FP_DB_URL"),
                System.getenv("FP_DB_USERNAME"),
                System.getenv("FP_DB_PASSWORD")
        );
    }

    private static String requireValue(
            String value,
            String variableName
    ) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(
                    "Missing configuration: " + variableName
            );
        }

        return value;
    }

    public String getUrl() {
        return url;
    }

    public String getUsername() {
        return username;
    }

    public String getPassword() {
        return password;
    }
}