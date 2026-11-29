package ba.fitnesspromjena.core.service;

import com.password4j.Argon2Function;
import com.password4j.types.Argon2;

final class PasswordHasher {

    private static final Argon2Function ARGON2 =
            Argon2Function.getInstance(
                    19456,
                    2,
                    1,
                    32,
                    Argon2.ID
            );

    String hash(String password) {
        return ARGON2.hash(password).getResult();
    }

    boolean matches(String password, String encoded) {
        return ARGON2.check(password, encoded);
    }
}