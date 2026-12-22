package com.codewalnut.catalog;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.function.Consumer;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

/** Really signed HS256 tokens (same algorithm and claim shape as auth-service), not mocked authentication. */
final class Tokens {
    static final String SECRET = "test-only-secret-for-integration-tests-0123456789";

    private Tokens() {}

    static String sign(String secret, Consumer<JwtClaimsSet.Builder> claims) {
        var encoder = new NimbusJwtEncoder(new ImmutableSecret<>(
                new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256")));
        JwtClaimsSet.Builder builder = JwtClaimsSet.builder();
        claims.accept(builder);
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), builder.build()))
                .getTokenValue();
    }

    static Consumer<JwtClaimsSet.Builder> valid(String subject, String... roles) {
        Instant now = Instant.now();
        return b -> b.issuer("codewalnut-catalog").subject(subject).issuedAt(now)
                .expiresAt(now.plusSeconds(1800)).claim("roles", List.of(roles));
    }

    static String viewer() { return sign(SECRET, valid("viewer", "VIEWER")); }
    static String admin() { return sign(SECRET, valid("admin", "ADMIN")); }

    static String bearer(String token) { return "Bearer " + token; }
}
