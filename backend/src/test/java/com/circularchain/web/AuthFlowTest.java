package com.circularchain.web;

import com.circularchain.security.JwtService;
import com.circularchain.support.PostgresIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.time.Instant;
import java.util.Date;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
class AuthFlowTest extends PostgresIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private JwtService jwtService;

    @AfterEach
    void tearDown() {
        cleanDatabase();
    }

    private String registerCollector() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Test Collector",
                                "phone", "9876543210",
                                "pin", "123456",
                                "city", "Coimbatore",
                                "preferredLanguage", "ta",
                                "consentAccepted", true))))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        return body.get("token").asText();
    }

    @Test
    void registerThenLoginReturnsTokenAndProfile() throws Exception {
        String token = registerCollector();
        assertThat(token).isNotBlank();

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "phone", "9876543210", "pin", "123456"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                .andExpect(jsonPath("$.user.role").value("COLLECTOR"))
                .andExpect(jsonPath("$.user.preferredLanguage").value("ta"))
                .andExpect(jsonPath("$.user.mustChangePin").value(false));

        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.phone").value("9876543210"));
    }

    @Test
    void sameOriginBrowserPostIsNotRejectedByCors() throws Exception {
        registerCollector();

        mockMvc.perform(post("/api/auth/login")
                        .header("Host", "localhost:8081")
                        .header("Origin", "http://localhost:8081")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "phone", "9876543210", "pin", "123456"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty());
    }

    @Test
    void crossOriginPostIsStillRejected() throws Exception {
        registerCollector();

        mockMvc.perform(post("/api/auth/login")
                        .header("Host", "localhost:8081")
                        .header("Origin", "https://evil.example")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "phone", "9876543210", "pin", "123456"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void unauthenticatedMeReturnsUnauthorized() throws Exception {
        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void expiredAndMalformedTokensAreRejected() throws Exception {
        registerCollector();
        Instant now = Instant.now();
        String expired = Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject("9876543210")
                .claim("role", "COLLECTOR")
                .claim("accountId", 1L)
                .claim("tv", 0)
                .issuedAt(Date.from(now.minusSeconds(7200)))
                .expiration(Date.from(now.minusSeconds(3600)))
                .signWith(Keys.hmacShaKeyFor(jwtService.signingKeyBytes()))
                .compact();

        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + expired))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/lots").header("Authorization", "Bearer " + expired))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer not.a.valid.token"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer "))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void registrationRequiresSixDigitPin() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Short Pin",
                                "phone", "9876543215",
                                "pin", "1234",
                                "consentAccepted", true))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void registrationRequiresConsent() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "No Consent",
                                "phone", "9876543216",
                                "pin", "123456"))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void wrongPinIsRejected() throws Exception {
        registerCollector();

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "phone", "9876543210", "pin", "999999"))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void duplicatePhoneCannotRegisterTwice() throws Exception {
        registerCollector();

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Second Person",
                                "phone", "9876543210",
                                "pin", "123456",
                                "consentAccepted", true))))
                .andExpect(status().isConflict());
    }

    @Test
    void invalidPhoneFailsValidation() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Bad Phone",
                                "phone", "12345",
                                "pin", "123456",
                                "consentAccepted", true))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void protectedEndpointsRequireAuthentication() throws Exception {
        mockMvc.perform(get("/api/lots")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/dashboard")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/uploads/images")).andExpect(status().isUnauthorized());
    }

    @Test
    void mediaWithoutAValidSignatureIsForbidden() throws Exception {
        mockMvc.perform(get("/api/media")
                        .param("p", "lots/2026/12/abcdef0123456789.jpg")
                        .param("l", "1")
                        .param("e", "9999999999")
                        .param("s", "not-a-real-signature"))
                .andExpect(status().isForbidden());
    }

    @Test
    void mediaPathThatIsNotSignedForALotIsForbidden() throws Exception {
        mockMvc.perform(get("/api/media")
                        .param("p", "lots/2026/12/abcdef0123456789.jpg")
                        .param("e", "9999999999")
                        .param("s", "not-a-real-signature"))
                .andExpect(status().isForbidden());
    }

    @Test
    void collectorCannotReachAdminOrRecyclerEndpoints() throws Exception {
        String token = registerCollector();

        mockMvc.perform(get("/api/admin/dashboard").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/recycler/lots").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    @Test
    void publicMaterialCatalogueNeedsNoToken() throws Exception {
        mockMvc.perform(get("/api/materials"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(6));
    }

    @Test
    void publicRegistrationCanNeverCreateAnAdmin() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Sneaky",
                                "phone", "9876543212",
                                "pin", "123456",
                                "consentAccepted", true,
                                "role", "ADMIN"))))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        assertThat(body.get("user").get("role").asText()).isEqualTo("COLLECTOR");
    }

    @Test
    void refreshTokenRotatesAndOldTokenStopsWorking() throws Exception {
        registerCollector();
        MvcResult login = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "phone", "9876543210", "pin", "123456"))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode body = objectMapper.readTree(login.getResponse().getContentAsString());
        String refreshToken = body.get("refreshToken").asText();

        MvcResult refreshed = mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", refreshToken))))
                .andExpect(status().isOk())
                .andReturn();
        String next = objectMapper.readTree(refreshed.getResponse().getContentAsString())
                .get("refreshToken").asText();
        assertThat(next).isNotEqualTo(refreshToken);

        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", refreshToken))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void reusingARotatedRefreshTokenEndsEverySession() throws Exception {
        registerCollector();
        MvcResult login = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "phone", "9876543210", "pin", "123456"))))
                .andExpect(status().isOk())
                .andReturn();
        String first = objectMapper.readTree(login.getResponse().getContentAsString())
                .get("refreshToken").asText();

        MvcResult refreshed = mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", first))))
                .andExpect(status().isOk())
                .andReturn();
        String second = objectMapper.readTree(refreshed.getResponse().getContentAsString())
                .get("refreshToken").asText();

        // A stolen token is presented after the real client rotated it.
        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", first))))
                .andExpect(status().isUnauthorized());

        // The legitimate client's current token must also be dead.
        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", second))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void pinChangeRevokesTheOldAccessToken() throws Exception {
        String token = registerCollector();

        MvcResult changed = mockMvc.perform(post("/api/auth/change-pin")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "currentPin", "123456", "newPin", "654321"))))
                .andExpect(status().isOk())
                .andReturn();
        String freshToken = objectMapper.readTree(changed.getResponse().getContentAsString())
                .get("token").asText();

        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + freshToken))
                .andExpect(status().isOk());
    }
}
