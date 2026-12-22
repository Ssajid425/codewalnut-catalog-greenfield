package com.codewalnut.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Full Spring context + real security filter chain + real MongoDB (Testcontainers).
 * Users are seeded by the application's own ApplicationRunner with real BCrypt hashes.
 */
@SpringBootTest(properties = "app.jwt-secret=" + LoginIntegrationTest.SECRET)
@AutoConfigureMockMvc
@Testcontainers
@ExtendWith(OutputCaptureExtension.class)
class LoginIntegrationTest {
    static final String SECRET = "test-only-secret-for-integration-tests-0123456789";

    @Container @ServiceConnection
    static MongoDBContainer mongo = new MongoDBContainer("mongo:7.0");

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    private MvcResult login(String body) throws Exception {
        return mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(body)).andReturn();
    }

    private Jwt decode(String token) {
        // Independent verification: signature (HS256 with the shared secret) and expiry.
        return NimbusJwtDecoder.withSecretKey(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"))
                .macAlgorithm(MacAlgorithm.HS256).build().decode(token);
    }

    @Test
    void viewerLoginIssuesSignedTokenWithServerDerivedRole() throws Exception {
        MvcResult result = login("{\"username\":\"viewer\",\"password\":\"ViewerDemo123!\"}");
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        String body = result.getResponse().getContentAsString();
        JsonNode node = json.readTree(body);
        assertThat(node.get("role").asText()).isEqualTo("VIEWER");
        assertThat(body).doesNotContainIgnoringCase("password").doesNotContain("$2a$");

        Jwt jwt = decode(node.get("accessToken").asText());
        assertThat(jwt.getSubject()).isEqualTo("viewer");
        assertThat(jwt.getClaimAsString("iss")).isEqualTo("codewalnut-catalog");
        assertThat(jwt.getClaimAsStringList("roles")).isEqualTo(List.of("VIEWER"));
        assertThat(Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt())).isEqualTo(Duration.ofMinutes(30));
        assertThat(jwt.getClaims().keySet()).containsExactlyInAnyOrder("iss", "sub", "iat", "exp", "roles");
    }

    @Test
    void adminLoginReturnsAdminRole() throws Exception {
        MvcResult result = login("{\"username\":\"admin\",\"password\":\"AdminDemo123!\"}");
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        JsonNode node = json.readTree(result.getResponse().getContentAsString());
        assertThat(node.get("role").asText()).isEqualTo("ADMIN");
        assertThat(decode(node.get("accessToken").asText()).getClaimAsStringList("roles")).isEqualTo(List.of("ADMIN"));
    }

    @Test
    void clientCannotChooseItsOwnRole() throws Exception {
        MvcResult result = login("{\"username\":\"viewer\",\"password\":\"ViewerDemo123!\",\"role\":\"ADMIN\"}");
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        assertThat(json.readTree(result.getResponse().getContentAsString()).get("role").asText()).isEqualTo("VIEWER");
    }

    @Test
    void wrongPasswordAndUnknownUserGetIdenticalGeneric401() throws Exception {
        MvcResult wrongPassword = login("{\"username\":\"viewer\",\"password\":\"WrongPassword1!\"}");
        MvcResult unknownUser = login("{\"username\":\"nobody\",\"password\":\"ViewerDemo123!\"}");
        assertThat(wrongPassword.getResponse().getStatus()).isEqualTo(401);
        assertThat(unknownUser.getResponse().getStatus()).isEqualTo(401);
        JsonNode a = json.readTree(wrongPassword.getResponse().getContentAsString());
        JsonNode b = json.readTree(unknownUser.getResponse().getContentAsString());
        assertThat(a.get("detail").asText()).isEqualTo("Invalid username or password");
        assertThat(b.get("detail")).isEqualTo(a.get("detail"));
        assertThat(wrongPassword.getResponse().getContentAsString()).doesNotContain("accessToken");
    }

    @Test
    void passwordLongerThanBcryptLimitIs401Not500() throws Exception {
        String longPassword = "x".repeat(100);
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"viewer\",\"password\":\"" + longPassword + "\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void blankMissingOrMalformedInputIs400() throws Exception {
        for (String body : List.of(
                "{\"username\":\"\",\"password\":\"ViewerDemo123!\"}",
                "{\"username\":\"viewer\",\"password\":\"   \"}",
                "{\"username\":\"viewer\"}",
                "{}",
                "not-json")) {
            mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    void passwordsNeverReachLogsOrErrorBodies(CapturedOutput output) throws Exception {
        // Malformed JSON with the secret as a bare token: Jackson echoes unrecognized tokens in its message.
        MvcResult malformed = login("{\"username\":\"viewer\",\"password\":SecretToken987}");
        MvcResult wrong = login("{\"username\":\"viewer\",\"password\":\"SecretToken987\"}");
        assertThat(malformed.getResponse().getStatus()).isEqualTo(400);
        assertThat(wrong.getResponse().getStatus()).isEqualTo(401);
        assertThat(malformed.getResponse().getContentAsString()).doesNotContain("SecretToken987");
        assertThat(wrong.getResponse().getContentAsString()).doesNotContain("SecretToken987");
        org.slf4j.LoggerFactory.getLogger(LoginIntegrationTest.class).warn("capture-control-marker");
        assertThat(output.getAll()).contains("capture-control-marker"); // proves application logs are captured
        assertThat(output.getAll()).doesNotContain("SecretToken987");
    }

    @Test
    void otherEndpointsAreDenied() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
    }
}
