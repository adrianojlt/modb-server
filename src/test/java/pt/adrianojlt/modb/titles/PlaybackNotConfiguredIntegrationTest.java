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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The test profile has no TMDB key, as a server without TMDB_API_KEY. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PlaybackNotConfiguredIntegrationTest {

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
    void sourcesEndpointAnswersWithoutTmdbKey() throws Exception {
        String token = registerAndGetAccessToken("no-key-sources@example.com");

        mockMvc.perform(get("/api/playback/sources")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.source").value("vidsrc"))
                .andExpect(jsonPath("$.sources.length()").value(5));

        assertThat(TMDB.requestCount()).isZero();
    }

    @Test
    void tmdbDependentPlaybackEndpointsAnswer503WithoutCallingTmdb() throws Exception {
        String token = registerAndGetAccessToken("no-key@example.com");

        mockMvc.perform(put("/api/sync/settings")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"payload\":{\"source\":\"vidlink\"}}"))
                .andExpect(status().isOk());

        String[] urls = {
                "/api/playback/movie/tt0133093",
                "/api/playback/series/tt0944947/seasons",
                "/api/playback/series/tt0944947/seasons/1/episodes",
                "/api/playback/series/tt0944947/seasons/1/episodes/1"
        };

        for (String url : urls) {
            mockMvc.perform(get(url).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.status").value(503));
        }

        assertThat(TMDB.requestCount()).isZero();
    }

    @Test
    void vidSrcMovieAnswersWithoutTmdbKeyAndWithoutCallingTmdb() throws Exception {
        String token = registerAndGetAccessToken("no-key-vidsrc@example.com");

        mockMvc.perform(get("/api/playback/movie/tt0133093")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.url").value(
                        "https://vidsrc.sh/embed/movie/tt0133093?autoplay=1&ds_lang=pob,por,eng"))
                .andExpect(jsonPath("$.source").value("vidsrc"))
                .andExpect(jsonPath("$.sourceLabel").value("VidSrc"));

        assertThat(TMDB.requestCount()).isZero();
    }

    private String registerAndGetAccessToken(String email) throws Exception {
        RegisterRequest request = new RegisterRequest(
                email,
                "secretPass123",
                "Playback User",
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
