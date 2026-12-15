package ba.fitnesspromjena.core.exception;

import java.sql.SQLException;

public class DuplicateEmailException extends SQLException {

    public DuplicateEmailException(SQLException cause) {
        super(
                "A user with this email already exists.",
                cause.getSQLState(),
                cause.getErrorCode(),
                cause
        );
    }
}