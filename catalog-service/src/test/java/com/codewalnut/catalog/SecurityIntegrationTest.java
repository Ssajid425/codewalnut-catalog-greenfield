package com.codewalnut.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** A2: real filter chain, real HS256 signature verification, real Mongo. */
class SecurityIntegrationTest extends MongoIntegrationTest {
    private static final String SEARCH = "/api/products/search?q=alpha";

    @Autowired MockMvc mvc;
    @Autowired MongoTemplate mongo;

    @AfterEach
    void restoreFixtures() { Fixtures.restore(mongo); }

    private ResultActions search(String authorization) throws Exception {
        var request = get(SEARCH);
        if (authorization != null) request.header(HttpHeaders.AUTHORIZATION, authorization);
        return mvc.perform(request);
    }

    private ResultActions setVisibility(String id, String token, String body) throws Exception {
        return mvc.perform(patch("/api/products/{id}/visibility", id)
                .header(HttpHeaders.AUTHORIZATION, Tokens.bearer(token))
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private boolean isActive(String id) {
        return mongo.findOne(Query.query(where("_id").is(id)), Product.class).active();
    }

    @Test
    void viewerAndAdminTokensCanSearch() throws Exception {
        search(Tokens.bearer(Tokens.viewer())).andExpect(status().isOk());
        search(Tokens.bearer(Tokens.admin())).andExpect(status().isOk());
    }

    @Test
    void missingOrMalformedTokenIs401() throws Exception {
        search(null).andExpect(status().isUnauthorized());
        search("Bearer not.a.jwt").andExpect(status().isUnauthorized());
        search("Bearer ").andExpect(status().isUnauthorized());
        search("Basic dmlld2VyOlZpZXdlckRlbW8xMjMh").andExpect(status().isUnauthorized());
    }

    @Test
    void tamperedPayloadIs401() throws Exception {
        String[] parts = Tokens.viewer().split("\\.");
        String forgedPayload = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(
                ("{\"iss\":\"codewalnut-catalog\",\"sub\":\"viewer\",\"roles\":[\"ADMIN\"],\"exp\":"
                        + Instant.now().plusSeconds(600).getEpochSecond() + "}").getBytes());
        search(Tokens.bearer(parts[0] + "." + forgedPayload + "." + parts[2])).andExpect(status().isUnauthorized());
    }

    @Test
    void unsignedAlgNoneTokenIs401() throws Exception {
        var enc = java.util.Base64.getUrlEncoder().withoutPadding();
        String header = enc.encodeToString("{\"alg\":\"none\"}".getBytes());
        String payload = enc.encodeToString(("{\"iss\":\"codewalnut-catalog\",\"sub\":\"admin\",\"roles\":[\"ADMIN\"],\"exp\":"
                + Instant.now().plusSeconds(600).getEpochSecond() + "}").getBytes());
        search(Tokens.bearer(header + "." + payload + ".")).andExpect(status().isUnauthorized());
    }

    @Test
    void tokenSignedWithAnotherSecretIs401() throws Exception {
        String forged = Tokens.sign("attacker-secret-attacker-secret-attacker-secret", Tokens.valid("viewer", "ADMIN"));
        search(Tokens.bearer(forged)).andExpect(status().isUnauthorized());
    }

    @Test
    void expiredTokenIs401() throws Exception {
        // Expired 10 minutes ago: well outside Spring's default 60 s clock-skew allowance.
        Instant past = Instant.now().minusSeconds(2400);
        String expired = Tokens.sign(Tokens.SECRET, b -> b.issuer("codewalnut-catalog").subject("viewer")
                .issuedAt(past).expiresAt(past.plusSeconds(1800)).claim("roles", List.of("VIEWER")));
        search(Tokens.bearer(expired)).andExpect(status().isUnauthorized());
    }

    @Test
    void tokenWithoutExpiryIs401() throws Exception {
        String noExp = Tokens.sign(Tokens.SECRET, b -> b.issuer("codewalnut-catalog").subject("viewer")
                .issuedAt(Instant.now()).claim("roles", List.of("VIEWER")));
        search(Tokens.bearer(noExp)).andExpect(status().isUnauthorized());
    }

    @Test
    void wrongIssuerIs401() throws Exception {
        String other = Tokens.sign(Tokens.SECRET, Tokens.valid("viewer", "VIEWER").andThen(b -> b.issuer("someone-else")));
        search(Tokens.bearer(other)).andExpect(status().isUnauthorized());
    }

    @Test
    void validTokenWithoutRequiredRoleIs403() throws Exception {
        search(Tokens.bearer(Tokens.sign(Tokens.SECRET, Tokens.valid("nobody")))).andExpect(status().isForbidden());
        search(Tokens.bearer(Tokens.sign(Tokens.SECRET, Tokens.valid("x", "viewer")))).andExpect(status().isForbidden());
    }

    @Test
    void viewerCannotChangeVisibility() throws Exception {
        setVisibility("FIX-007", Tokens.viewer(), "{\"active\":false}").andExpect(status().isForbidden());
        assertThat(isActive("FIX-007")).isTrue();
    }

    @Test
    void unauthenticatedVisibilityChangeIs401() throws Exception {
        mvc.perform(patch("/api/products/FIX-007/visibility").contentType(MediaType.APPLICATION_JSON)
                .content("{\"active\":false}")).andExpect(status().isUnauthorized());
        assertThat(isActive("FIX-007")).isTrue();
    }

    @Test
    void adminHideRemovesFromSearchForBothRolesAndUnhideRestores() throws Exception {
        String officeAlpha = "/api/products/search?q=alpha&category=OFFICE";
        mvc.perform(get(officeAlpha).header(HttpHeaders.AUTHORIZATION, Tokens.bearer(Tokens.viewer())))
                .andExpect(jsonPath("$.items[0].id").value("FIX-007"));

        setVisibility("FIX-007", Tokens.admin(), "{\"active\":false}").andExpect(status().isNoContent());
        assertThat(isActive("FIX-007")).isFalse();
        for (String token : List.of(Tokens.viewer(), Tokens.admin())) {
            mvc.perform(get(officeAlpha).header(HttpHeaders.AUTHORIZATION, Tokens.bearer(token)))
                    .andExpect(jsonPath("$.total").value(0))
                    .andExpect(jsonPath("$.items").isEmpty());
        }

        setVisibility("FIX-007", Tokens.admin(), "{\"active\":true}").andExpect(status().isNoContent());
        mvc.perform(get(officeAlpha).header(HttpHeaders.AUTHORIZATION, Tokens.bearer(Tokens.viewer())))
                .andExpect(jsonPath("$.items[0].id").value("FIX-007"))
                .andExpect(jsonPath("$.total").value(1));
    }

    @Test
    void visibilityUpdateIsIdempotentAndTouchesOnlyActive() throws Exception {
        Product before = mongo.findOne(Query.query(where("_id").is("FIX-001")), Product.class);
        setVisibility("FIX-001", Tokens.admin(), "{\"active\":true}").andExpect(status().isNoContent());
        setVisibility("FIX-001", Tokens.admin(), "{\"active\":true}").andExpect(status().isNoContent());
        assertThat(mongo.findOne(Query.query(where("_id").is("FIX-001")), Product.class)).isEqualTo(before);
    }

    @Test
    void unknownProductIs404() throws Exception {
        setVisibility("NOPE-999", Tokens.admin(), "{\"active\":false}").andExpect(status().isNotFound());
    }

    @Test
    void invalidVisibilityBodyIs400() throws Exception {
        for (String body : List.of("{}", "{\"active\":null}", "{\"active\":\"false\"}", "{\"active\":0}",
                "{\"active\":\"yes\"}", "null", "not-json", "")) {
            setVisibility("FIX-007", Tokens.admin(), body).andExpect(status().isBadRequest());
        }
        assertThat(isActive("FIX-007")).isTrue();
    }

    @Test
    void healthIsPublicAndOtherRoutesDenied() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
        mvc.perform(get("/api/products").header(HttpHeaders.AUTHORIZATION, Tokens.bearer(Tokens.admin())))
                .andExpect(status().isForbidden());
    }
}
