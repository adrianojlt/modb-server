package pt.adrianojlt.modb.titles;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.fasterxml.jackson.databind.ObjectMapper;

import pt.adrianojlt.modb.auth.TestAccounts;
import pt.adrianojlt.modb.auth.dto.RegisterRequest;
import pt.adrianojlt.modb.auth.repository.AuthExchangeCodeRepository;
import pt.adrianojlt.modb.auth.repository.AuthSessionRepository;
import pt.adrianojlt.modb.auth.repository.DeviceCodeRepository;
import pt.adrianojlt.modb.auth.repository.UserRepository;
import pt.adrianojlt.modb.sync.repository.UserSyncRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The test profile has no TMDB key, as a server without TMDB_API_KEY. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TitleSearchNotConfiguredIntegrationTest {

    private static final FakeTmdb TMDB = new FakeTmdb();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserSyncRepository userSyncRepository;

    @Autowired
    private DeviceCodeRepository deviceCodeRepository;

    @Autowired
    private AuthSessionRepository authSessionRepository;

    @Autowired
    private AuthExchangeCodeRepository exchangeCodeRepository;

    @DynamicPropertySource
    static void useFakeTmdb(DynamicPropertyRegistry registry) {
        registry.add("app.tmdb.base-url", TMDB::baseUrl);
    }

    @AfterAll
    static void stopFakeTmdb() {
        TMDB.stop();
    }

    @BeforeEach
    void cleanDatabaseAndFakeTmdb() {
        TMDB.reset();

        userSyncRepository.deleteAll();
        exchangeCodeRepository.deleteAll();
        deviceCodeRepository.deleteAll();
        authSessionRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void bothEndpointsAnswer503WithoutCallingTmdb() throws Exception {
        String token = registerAndGetAccessToken("no-key@example.com");

        for (String url : new String[] {"/api/titles/search?q=matrix", "/api/titles/movie/603/imdb-id"}) {
            mockMvc.perform(get(url).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.status").value(503));
        }

        assertThat(TMDB.requestCount()).isZero();
    }

    @Test
    void personAnswers503WithoutCallingTmdb() throws Exception {
        String token = registerAndGetAccessToken("person-no-key@example.com");

        mockMvc.perform(get("/api/people/525").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value(503));

        assertThat(TMDB.requestCount()).isZero();
    }

    private String registerAndGetAccessToken(String email) throws Exception {
        RegisterRequest request = new RegisterRequest(
                email,
                "secretPass123",
                "Titles User",
                "web",
                "Browser");
        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andReturn();
        TestAccounts.approve(userRepository, email);

        return objectMapper.readTree(result.getResponse().getContentAsString())
                .get("accessToken")
                .asText();
    }
}
