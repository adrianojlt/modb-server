package pt.adrianojlt.modb.auth.security;

import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import pt.adrianojlt.modb.auth.entity.UserRole;

@Component
public class AdminRoleResolver {

    private final Set<String> adminEmails;

    public AdminRoleResolver(@Value("${app.security.admin-emails:}") String adminEmails) {
        this.adminEmails = Arrays.stream(adminEmails.split(","))
                .map(String::trim)
                .filter(email -> !email.isEmpty())
                .map(email -> email.toLowerCase(Locale.ROOT))
                .collect(Collectors.toUnmodifiableSet());
    }

    public boolean isAdminEmail(String email) {
        if (email == null || email.isBlank()) {
            return false;
        }

        return adminEmails.contains(email.trim().toLowerCase(Locale.ROOT));
    }

    public UserRole resolveRole(String email, UserRole currentRole) {
        if (isAdminEmail(email)) {
            return UserRole.ADMIN;
        }

        return currentRole != null ? currentRole : UserRole.USER;
    }
}
