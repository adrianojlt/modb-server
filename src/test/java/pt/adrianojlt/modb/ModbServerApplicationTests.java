package pt.adrianojlt.modb;

import java.util.List;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ModbServerApplicationTests {

    private static final String HEALTH_ENDPOINT = "/api/health";
    private static final List<String> EXPECTED_TABLES = List.of(
            "users",
            "auth_sessions",
            "device_codes",
            "auth_exchange_codes",
            "user_sync",
            "telemetry_events",
            "installs",
            "recommendations");

    @Autowired
    private Flyway flyway;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void healthEndpointReturnsOk() throws Exception {
        mockMvc.perform(get(HEALTH_ENDPOINT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ok"));
    }

    @Test
    void flywayCreatesAllSchemaTables() {
        MigrationInfo[] applied = flyway.info().applied();

        assertThat(applied).hasSize(4);
        assertThat(applied[0].getVersion().getVersion()).isEqualTo("1");
        assertThat(applied[1].getVersion().getVersion()).isEqualTo("2");
        assertThat(applied[2].getVersion().getVersion()).isEqualTo("3");
        assertThat(applied[3].getVersion().getVersion()).isEqualTo("4");

        for (String table : EXPECTED_TABLES) {
            Integer rowCount = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
            assertThat(rowCount).as("table %s should be queryable", table).isNotNull();
        }
    }
}
