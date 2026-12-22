package com.codewalnut.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

class TokenServiceTest {
    private static final SecretKeySpec KEY = key("unit-test-secret-0123456789-0123456789-abcdef");
    private final TokenService service = new TokenService(new NimbusJwtEncoder(new ImmutableSecret<>(KEY)));

    private static SecretKeySpec key(String secret) {
        return new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    private static Jwt decodeWith(SecretKeySpec key, String token) {
        return NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build().decode(token);
    }

    @Test
    void tokenCarriesRequiredClaimsAndNothingSensitive() {
        Instant before = Instant.now().minusSeconds(1);
        String token = service.issue(new UserAccount("admin", "$2a$10$hash-must-not-leak", "ADMIN"));
        Jwt jwt = decodeWith(KEY, token);

        assertThat(jwt.getSubject()).isEqualTo("admin");
        assertThat(jwt.getClaimAsString("iss")).isEqualTo("codewalnut-catalog");
        assertThat(jwt.getClaimAsStringList("roles")).isEqualTo(List.of("ADMIN"));
        assertThat(jwt.getIssuedAt()).isAfter(before);
        assertThat(Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt())).isEqualTo(Duration.ofMinutes(30));
        assertThat(jwt.getHeaders().get("alg")).isEqualTo("HS256");
        assertThat(token).doesNotContain("hash-must-not-leak");
        assertThat(jwt.getClaims().keySet()).containsExactlyInAnyOrder("iss", "sub", "iat", "exp", "roles");
    }

    @Test
    void tokenDoesNotVerifyWithAnotherSecret() {
        String token = service.issue(new UserAccount("viewer", "x", "VIEWER"));
        assertThatThrownBy(() -> decodeWith(key("a-different-secret-0123456789-0123456789-xyz"), token))
                .isInstanceOf(JwtException.class);
    }
}
