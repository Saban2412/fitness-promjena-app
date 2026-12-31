package ba.fitnesspromjena.core.service;

import com.password4j.Argon2Function;
import com.password4j.types.Argon2;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.Locale;

final class InvitationPin {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Argon2Function HASH = Argon2Function.getInstance(19456, 2, 1, 32, Argon2.ID);

    private InvitationPin() {}

    static String generate() {
        return String.format(Locale.ROOT, "%06d", RANDOM.nextInt(1_000_000));
    }

    static boolean valid(String pin) {
        return pin != null && pin.matches("[0-9]{6}");
    }

    private static byte[] digest(String scope, String pin, byte[] salt) {
        return HASH.hash((scope + ":" + pin).getBytes(StandardCharsets.UTF_8), salt).getBytes();
    }

    // V1 token_hash is CHAR(64). 16 bytes of salt + 32 bytes of Argon2id output.
    static String encode(String scope, String pin) {
        byte[] salt = new byte[16];
        RANDOM.nextBytes(salt);
        return Base64.getEncoder().encodeToString(
                ByteBuffer.allocate(48).put(salt).put(digest(scope, pin, salt)).array());
    }

    static boolean matches(String scope, String pin, String encoded) {
        if (!valid(pin) || encoded == null || encoded.length() != 64) return false;
        byte[] bytes = Base64.getDecoder().decode(encoded);
        return bytes.length == 48 && MessageDigest.isEqual(Arrays.copyOfRange(bytes, 16, 48),
                digest(scope, pin, Arrays.copyOf(bytes, 16)));
    }
}
