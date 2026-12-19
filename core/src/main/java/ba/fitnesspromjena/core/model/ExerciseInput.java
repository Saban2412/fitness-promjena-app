package ba.fitnesspromjena.core.model;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Set;

public record ExerciseInput(String name, String description, String videoUrl) {
    public ExerciseInput {
        name = clean(name);
        description = clean(description);
        videoUrl = clean(videoUrl);
        if (name == null || name.codePointCount(0, name.length()) > 150)
            throw new IllegalArgumentException("Unesite naziv do 150 znakova.");
        if (description != null && description.getBytes(StandardCharsets.UTF_8).length > 65535)
            throw new IllegalArgumentException("Opis je predug.");
        if (videoUrl != null && !validLink(videoUrl))
            throw new IllegalArgumentException("Unesite HTTPS link na YouTube video ili ostavite polje prazno.");
    }

    private static String clean(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private static boolean validLink(String value) {
        if (value.length() > 500) return false;
        try {
            URI uri = URI.create(value);
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null
                    || uri.getUserInfo() != null || uri.getPort() != -1) return false;
            String host = uri.getHost().toLowerCase(java.util.Locale.ROOT);
            String path = uri.getRawPath();
            if (host.equals("youtu.be")) return path.matches("/[A-Za-z0-9_-]{11}/?");
            if (!Set.of("youtube.com", "www.youtube.com", "m.youtube.com").contains(host)) return false;
            return path.matches("/(shorts|embed|live)/[A-Za-z0-9_-]{11}/?")
                    || (path.equals("/watch") && uri.getRawQuery() != null
                    && java.util.Arrays.stream(uri.getRawQuery().split("&"))
                    .anyMatch(p -> p.matches("v=[A-Za-z0-9_-]{11}")));
        } catch (IllegalArgumentException invalid) {
            return false;
        }
    }
}
