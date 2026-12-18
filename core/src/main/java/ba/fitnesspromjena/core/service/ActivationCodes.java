package ba.fitnesspromjena.core.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

final class ActivationCodes {
    private static final SecureRandom RANDOM = new SecureRandom();

    private ActivationCodes() {}

    static String issue(long clientId) {
        byte[] secret = new byte[24];
        RANDOM.nextBytes(secret);
        return clientId + "." + Base64.getUrlEncoder().withoutPadding().encodeToString(secret);
    }

    static long clientId(String code) {
        if (code == null || code.length() > 52 || !code.matches("[1-9][0-9]{0,18}[.][A-Za-z0-9_-]{32}")) {
            return 0;
        }
        try {
            return Long.parseLong(code.substring(0, code.indexOf('.')));
        } catch (NumberFormatException overflow) {
            return 0;
        }
    }

    static String hash(String code) {
        try {
            var digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(code.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    static boolean matches(String code, String hash) {
        return MessageDigest.isEqual(hash(code).getBytes(StandardCharsets.US_ASCII),
                hash.getBytes(StandardCharsets.US_ASCII));
    }
}
