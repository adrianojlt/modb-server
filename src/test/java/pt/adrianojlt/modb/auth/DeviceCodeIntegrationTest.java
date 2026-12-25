package pt.adrianojlt.modb.auth;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import pt.adrianojlt.modb.auth.dto.DeviceApproveRequest;
import pt.adrianojlt.modb.auth.dto.DeviceCodeRequest;
import pt.adrianojlt.modb.auth.dto.DevicePollRequest;
import pt.adrianojlt.modb.auth.dto.RegisterRequest;
import pt.adrianojlt.modb.auth.entity.DeviceCode;
import pt.adrianojlt.modb.auth.repository.AuthExchangeCodeRepository;
import pt.adrianojlt.modb.auth.repository.AuthSessionRepository;
import pt.adrianojlt.modb.auth.repository.DeviceCodeRepository;
import pt.adrianojlt.modb.auth.repository.UserRepository;
import pt.adrianojlt.modb.auth.security.OpaqueTokenService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class DeviceCodeIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private OpaqueTokenService opaqueTokenService;

    @Autowired
    private DeviceCodeRepository deviceCodeRepository;

    @Autowired
    private AuthSessionRepository authSessionRepository;

    @Autowired
    private AuthExchangeCodeRepository exchangeCodeRepository;

    @BeforeEach
    void cleanDatabase() {
        exchangeCodeRepository.deleteAll();
        deviceCodeRepository.deleteAll();
        authSessionRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void fullDeviceCodeFlowPendingApproveApprovedAndSingleUse() throws Exception {
        DeviceCodeRequest startRequest = new DeviceCodeRequest("tv", "Living Room Shield");
        MvcResult startResult = mockMvc.perform(post("/api/auth/device")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(startRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deviceCode").isNotEmpty())
                .andExpect(jsonPath("$.userCode").isNotEmpty())
                .andExpect(jsonPath("$.verificationUrl").value("http://localhost:5173/link"))
                .andExpect(jsonPath("$.expiresIn").value(600))
                .andExpect(jsonPath("$.intervalSeconds").value(5))
                .andReturn();

        JsonNode startBody = objectMapper.readTree(startResult.getResponse().getContentAsString());
        String deviceCode = startBody.get("deviceCode").asText();
        String userCode = startBody.get("userCode").asText();

        assertThat(userCode).matches("^[ABCDEFGHJKLMNPQRSTUVWXYZ23456789]{3}-[ABCDEFGHJKLMNPQRSTUVWXYZ23456789]{3}$");

        mockMvc.perform(post("/api/auth/device/poll")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new DevicePollRequest(deviceCode))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("pending"))
                .andExpect(jsonPath("$.accessToken").doesNotExist());

        mockMvc.perform(post("/api/auth/device/approve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new DeviceApproveRequest(userCode))))
                .andExpect(status().isUnauthorized());

        String webAccessToken = registerAndGetAccessToken("tvowner@example.com");
        String unformattedInput = "  " + userCode.replace("-", " ").toLowerCase() + "  ";

        mockMvc.perform(post("/api/auth/device/approve")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + webAccessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new DeviceApproveRequest(unformattedInput))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("approved"))
                .andExpect(jsonPath("$.deviceType").value("tv"))
                .andExpect(jsonPath("$.deviceName").value("Living Room Shield"));

        MvcResult pollApprovedResult = mockMvc.perform(post("/api/auth/device/poll")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new DevicePollRequest(deviceCode))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("approved"))
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                .andExpect(jsonPath("$.user.email").value("tvowner@example.com"))
                .andReturn();

        String tvAccessToken = objectMapper.readTree(pollApprovedResult.getResponse().getContentAsString())
                .get("accessToken")
                .asText();

        mockMvc.perform(get("/api/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tvAccessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("tvowner@example.com"));

        mockMvc.perform(post("/api/auth/device/poll")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new DevicePollRequest(deviceCode))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("expired"))
                .andExpect(jsonPath("$.accessToken").doesNotExist());

        mockMvc.perform(post("/api/auth/device/approve")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + webAccessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new DeviceApproveRequest(userCode))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void expiredAndUnknownDeviceCodesAreHandledCleanly() throws Exception {
        String webAccessToken = registerAndGetAccessToken("expired@example.com");

        mockMvc.perform(post("/api/auth/device/approve")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + webAccessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new DeviceApproveRequest("BAD"))))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/auth/device/approve")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + webAccessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new DeviceApproveRequest("AAA-BBB"))))
                .andExpect(status().isNotFound());

        String rawExpiredDeviceCode = opaqueTokenService.generateOpaqueToken();
        Instant past = Instant.now().minus(15, ChronoUnit.MINUTES);
        deviceCodeRepository.save(new DeviceCode(
                "K7M-9P2",
                opaqueTokenService.sha256Hex(rawExpiredDeviceCode),
                "tv",
                "Old TV",
                past.minus(10, ChronoUnit.MINUTES),
                past));

        mockMvc.perform(post("/api/auth/device/approve")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + webAccessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new DeviceApproveRequest("K7M-9P2"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Device code has expired"));

        mockMvc.perform(post("/api/auth/device/poll")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new DevicePollRequest(rawExpiredDeviceCode))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("expired"))
                .andExpect(jsonPath("$.accessToken").doesNotExist());
    }

    private String registerAndGetAccessToken(String email) throws Exception {
        RegisterRequest request = new RegisterRequest(email, "secretPass123", "Web User", "web", "Chrome");
        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andReturn();

        return objectMapper.readTree(result.getResponse().getContentAsString())
                .get("accessToken")
                .asText();
    }
}
