package ba.fitnesspromjena.core.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PasswordHasherTest {

    private final PasswordHasher hasher =
            new PasswordHasher();

    @Test
    void generatesSaltedHashesThatFitTheColumn() {

        String password = "Samo za testiranje 42!";

        String first = hasher.hash(password);
        String second = hasher.hash(password);

        assertTrue(
                first.startsWith(
                        "$argon2id$v=19$m=19456,t=2,p=1$"
                )
        );

        assertTrue(first.length() <= 255);

        assertNotEquals(first, second);

        assertTrue(hasher.matches(password, first));

        assertTrue(hasher.matches(password, second));
    }

    @Test
    void preservesSpacesCaseAndUnicode() {

        String password = "  Želim testirati Č i ć!  ";

        String hash = hasher.hash(password);

        assertTrue(hasher.matches(password, hash));

        assertFalse(
                hasher.matches(password.strip(), hash)
        );

        assertFalse(
                hasher.matches(
                        password.replace('Č', 'č'),
                        hash
                )
        );
    }
}