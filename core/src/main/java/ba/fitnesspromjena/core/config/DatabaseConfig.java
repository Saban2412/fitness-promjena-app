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
        this.url = requireValue(url, "FP_DB_URL");
        this.username = requireValue(username, "FP_DB_USERNAME");
        this.password = requireValue(password, "FP_DB_PASSWORD");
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