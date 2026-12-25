package pt.adrianojlt.modb.telemetry;

import java.util.List;
import java.util.Map;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import static org.assertj.core.api.Assertions.assertThat;

class InstallMigrationTest {

    private static final String DB_URL =
            "jdbc:h2:mem:install-migration;MODE=MariaDB;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1";

    private final DriverManagerDataSource dataSource = new DriverManagerDataSource(DB_URL, "sa", "");
    private final JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);

    @Test
    void backfillCreatesOneUnconfirmedInstallPerInstallIdFromItsLatestEvent() {
        migrateTo(MigrationVersion.fromVersion("2"));
        jdbcTemplate.update("INSERT INTO users (id, email) VALUES (7, 'viewer@example.com')");

        insertEvent("install-a", "2026-12-20 10:00:00", "1.0", "phone", null);
        insertEvent("install-a", "2026-12-22 11:30:00.123456", "1.1", "unknown", null);
        insertEvent("install-a", "2026-12-22 11:30:00.123456", "1.2", "tv", 7L);
        insertEvent("install-b", "2026-12-21 09:00:00", "2.0", "phone", null);
        insertEvent("install-a", "2026-12-21 08:00:00", "0.9", "phone", null);
        insertEvent("", "2026-12-21 08:00:00", "0.9", "phone", null);
        insertEvent("not/url safe", "2026-12-21 08:00:00", "0.9", "phone", null);

        migrateTo(MigrationVersion.LATEST);

        List<Map<String, Object>> installs = jdbcTemplate.queryForList("""
                SELECT install_id, app_version, device_type, user_id, confirmed_at,
                       CAST(first_seen_at AS VARCHAR(40)) AS first_seen,
                       CAST(last_seen_at AS VARCHAR(40)) AS last_seen
                FROM installs
                ORDER BY install_id
                """);

        assertThat(installs).hasSize(2);
        assertThat(installs.get(0))
                .containsEntry("install_id", "install-a")
                .containsEntry("app_version", "1.2")
                .containsEntry("device_type", "tv")
                .containsEntry("user_id", 7L)
                .containsEntry("confirmed_at", null)
                .containsEntry("first_seen", "2026-12-20 10:00:00")
                .containsEntry("last_seen", "2026-12-22 11:30:00.123456");
        assertThat(installs.get(1))
                .containsEntry("install_id", "install-b")
                .containsEntry("app_version", "2.0")
                .containsEntry("device_type", "phone")
                .containsEntry("user_id", null)
                .containsEntry("confirmed_at", null)
                .containsEntry("first_seen", "2026-12-21 09:00:00")
                .containsEntry("last_seen", "2026-12-21 09:00:00");
    }

    private void migrateTo(MigrationVersion target) {
        Flyway.configure()
                .dataSource(dataSource)
                .locations("classpath:db/migration")
                .target(target)
                .load()
                .migrate();
    }

    private void insertEvent(
            String installId,
            String createdAt,
            String appVersion,
            String deviceType,
            Long userId) {
        jdbcTemplate.update(
                """
                INSERT INTO telemetry_events
                    (install_id, created_at, app_version, device_type, user_id, event_type, outcome)
                VALUES (?, ?, ?, ?, ?, 'app_open', 'info')
                """,
                installId,
                createdAt,
                appVersion,
                deviceType,
                userId);
    }
}
