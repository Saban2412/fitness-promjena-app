package ba.fitnesspromjena.core.model;

public record ClientSummary(long id, String firstName, String lastName, UserStatus status) {
    public String fullName() {
        return firstName + " " + lastName;
    }
}
