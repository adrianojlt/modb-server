package pt.adrianojlt.modb.auth.entity;

public enum UserRole {
    PENDING("ROLE_PENDING"),
    USER("ROLE_USER"),
    ADMIN("ROLE_ADMIN");

    private final String authority;

    UserRole(String authority) {
        this.authority = authority;
    }

    public String authority() {
        return authority;
    }
}
