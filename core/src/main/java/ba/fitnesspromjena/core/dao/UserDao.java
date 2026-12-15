package ba.fitnesspromjena.core.dao;

import ba.fitnesspromjena.core.model.User;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Optional;

public interface UserDao {

    long insert(
            Connection connection,
            User user
    ) throws SQLException;

    Optional<User> findById(
            Connection connection,
            long id
    ) throws SQLException;

    Optional<User> findByEmail(
            Connection connection,
            String email
    ) throws SQLException;

    boolean updateProfile(
            Connection connection,
            long id,
            String firstName,
            String lastName
    ) throws SQLException;
}