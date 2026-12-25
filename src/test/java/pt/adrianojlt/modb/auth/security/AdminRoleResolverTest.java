package pt.adrianojlt.modb.auth.security;

import org.junit.jupiter.api.Test;

import pt.adrianojlt.modb.auth.entity.UserRole;

import static org.assertj.core.api.Assertions.assertThat;

class AdminRoleResolverTest {

    @Test
    void resolvesAdminCaseInsensitivelyFromCommaSeparatedList() {
        AdminRoleResolver resolver = new AdminRoleResolver(" Admin@Example.com , boss@modb.app , ");

        assertThat(resolver.isAdminEmail("admin@example.com")).isTrue();
        assertThat(resolver.isAdminEmail("BOSS@MODB.APP")).isTrue();
        assertThat(resolver.isAdminEmail("user@example.com")).isFalse();
        assertThat(resolver.resolveRole("admin@example.com", UserRole.USER)).isEqualTo(UserRole.ADMIN);
        assertThat(resolver.resolveRole("user@example.com", UserRole.USER)).isEqualTo(UserRole.USER);
    }

    @Test
    void handlesEmptyAdminEmailConfig() {
        AdminRoleResolver resolver = new AdminRoleResolver("");

        assertThat(resolver.isAdminEmail("admin@example.com")).isFalse();
        assertThat(resolver.resolveRole("admin@example.com", null)).isEqualTo(UserRole.USER);
    }
}
