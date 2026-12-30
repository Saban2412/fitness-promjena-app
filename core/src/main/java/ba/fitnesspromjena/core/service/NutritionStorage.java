package ba.fitnesspromjena.core.service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Locale;
import java.util.UUID;
import org.apache.pdfbox.Loader;

final class NutritionStorage {
    static final int LIMIT = 10 * 1024 * 1024;
    private final Path root;

    NutritionStorage(Path root) {
        if (!root.isAbsolute()) throw new IllegalArgumentException("Expected absolute nutrition directory");
        this.root = root.normalize();
    }

    static Path location() {
        String value = System.getenv("FP_NUTRITION_DIR");
        return value == null || value.isBlank() ? Path.of(System.getProperty("user.home"),".fitness-promjena","nutrition")
                : Path.of(value);
    }

    static byte[] validate(Path file) {
        String name = file.getFileName().toString();
        if (name.length()>255 || !name.toLowerCase(Locale.ROOT).endsWith(".pdf")
                || name.codePoints().anyMatch(Character::isISOControl)
                || !Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)) throw new IllegalArgumentException();
        try (var stream = Files.newInputStream(file,LinkOption.NOFOLLOW_LINKS)) {
            byte[] bytes = stream.readNBytes(LIMIT+1);
            if (bytes.length>LIMIT || bytes.length<8 || bytes[0]!='%' || bytes[1]!='P' || bytes[2]!='D'
                    || bytes[3]!='F' || bytes[4]!='-') throw new IllegalArgumentException();
            try (var pdf = Loader.loadPDF(bytes)) {
                if (pdf.isEncrypted() || pdf.getNumberOfPages()<1 || pdf.getNumberOfPages()>100)
                    throw new IllegalArgumentException();
                for (var page : pdf.getPages()) {
                    var box = page.getCropBox();
                    if (!(box.getWidth()>0 && box.getHeight()>0)) throw new IllegalArgumentException();
                }
            }
            return bytes;
        } catch (IOException | RuntimeException failure) {
            throw new IllegalArgumentException("Invalid or unreadable PDF");
        }
    }

    String save(byte[] bytes) {
        String key = UUID.randomUUID()+".pdf";
        Path target = root.resolve(key);
        try {
            Files.createDirectories(root);
            Files.createFile(target);
            try { Files.write(target,bytes,StandardOpenOption.WRITE,LinkOption.NOFOLLOW_LINKS); }
            catch (IOException failure) { discard(key); throw failure; }
            return key;
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    byte[] read(String key, int size) {
        if (!key.matches("[a-f0-9]{8}(-[a-f0-9]{4}){3}-[a-f0-9]{12}[.]pdf") || size<=0 || size>LIMIT)
            throw new IllegalStateException("Unavailable PDF");
        try (var stream=Files.newInputStream(root.resolve(key),LinkOption.NOFOLLOW_LINKS)) {
            var bytes = stream.readNBytes(size+1);
            if (bytes.length!=size) throw new IllegalStateException("Incomplete PDF");
            return bytes;
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    void discard(String key) {
        try { Files.deleteIfExists(root.resolve(key)); }
        catch (IOException ignored) { /* A failed cleanup must not hide the transaction error. */ }
    }
}
