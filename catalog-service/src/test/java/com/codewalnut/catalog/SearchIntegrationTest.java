package com.codewalnut.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** A3–A7 through HTTP against the full 50,007-document seed. */
class SearchIntegrationTest extends MongoIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    private MockHttpServletRequestBuilder search() {
        return get("/api/products/search").header(HttpHeaders.AUTHORIZATION, Tokens.bearer(Tokens.viewer()));
    }

    private JsonNode ok(MockHttpServletRequestBuilder request) throws Exception {
        var response = mvc.perform(request).andExpect(status().isOk()).andReturn().getResponse();
        return json.readTree(response.getContentAsString());
    }

    private static List<String> ids(JsonNode body) {
        List<String> ids = new ArrayList<>();
        body.get("items").forEach(item -> ids.add(item.get("id").asText()));
        return ids;
    }

    @Test
    void a3_trimmedCaseInsensitivePrefixWithCategoryReturnsActiveFixturesInOrder() throws Exception {
        JsonNode body = ok(search().param("q", " ALPHA ").param("category", "TOOLS"));
        assertThat(ids(body)).containsExactly("FIX-001", "FIX-002", "FIX-003");
        assertThat(body.get("total").asLong()).isEqualTo(3);
    }

    @Test
    void a3_itemsExposeOnlyPublicFields() throws Exception {
        JsonNode first = ok(search().param("q", "alpha").param("category", "TOOLS")).get("items").get(0);
        List<String> fields = new ArrayList<>();
        first.fieldNames().forEachRemaining(fields::add);
        assertThat(fields).containsExactlyInAnyOrder("id", "name", "category", "priceCents");
        assertThat(first.get("name").asText()).isEqualTo("Alpha Drill");
        assertThat(first.get("priceCents").asLong()).isEqualTo(10000);
    }

    @Test
    void a3_hiddenProductIsNeverReturned() throws Exception {
        assertThat(ids(ok(search().param("q", "alpha hidden")))).isEmpty();
        assertThat(ids(ok(search().param("q", "alpha").param("size", "100")))).doesNotContain("FIX-004");
    }

    @Test
    void a4_regexCharactersAreLiteral() throws Exception {
        assertThat(ids(ok(search().param("q", "A+B")))).containsExactly("FIX-005");
        JsonNode dotStar = ok(search().param("q", ".*"));
        assertThat(ids(dotStar)).isEmpty();
        assertThat(dotStar.get("total").asLong()).isZero();
        for (String q : List.of("^", "$", "(", "[", "\\", "a|b", "?", "a.")) {
            assertThat(ok(search().param("q", q)).get("total").asLong()).as("q=%s", q).isZero();
        }
    }

    @Test
    void a5_officeCategoryAndInvalidCategory() throws Exception {
        assertThat(ids(ok(search().param("q", "alpha").param("category", "OFFICE")))).containsExactly("FIX-007");
        mvc.perform(search().param("category", "TO")).andExpect(status().isBadRequest());
        mvc.perform(search().param("category", "tools")).andExpect(status().isBadRequest());
        assertThat(ok(search().param("q", "alpha").param("category", "  TOOLS  ")).get("total").asLong()).isEqualTo(3);
    }

    @Test
    void a6_paginationIsAppliedInDatabaseWithStableTotals() throws Exception {
        JsonNode p0 = ok(search().param("q", "alpha").param("category", "TOOLS").param("size", "2").param("page", "0"));
        assertThat(ids(p0)).containsExactly("FIX-001", "FIX-002");
        assertThat(p0.get("page").asInt()).isZero();
        assertThat(p0.get("size").asInt()).isEqualTo(2);
        assertThat(p0.get("total").asLong()).isEqualTo(3);
        assertThat(p0.get("totalPages").asLong()).isEqualTo(2);

        JsonNode p1 = ok(search().param("q", "alpha").param("category", "TOOLS").param("size", "2").param("page", "1"));
        assertThat(ids(p1)).containsExactly("FIX-003");

        JsonNode p2 = ok(search().param("q", "alpha").param("category", "TOOLS").param("size", "2").param("page", "2"));
        assertThat(ids(p2)).isEmpty();
        assertThat(p2.get("total").asLong()).isEqualTo(3);
        assertThat(p2.get("totalPages").asLong()).isEqualTo(2);
    }

    @ParameterizedTest
    @ValueSource(strings = {"page=-1", "page=1001", "size=0", "size=101", "size=abc", "page=1.5",
            "page=99999999999", "category=TO", "category=ELECTRONIC"})
    void a7_invalidParametersAre400(String param) throws Exception {
        String[] kv = param.split("=", 2);
        mvc.perform(search().param(kv[0], kv[1])).andExpect(status().isBadRequest());
    }

    @Test
    void a7_queryLongerThan80CharactersAfterTrimIs400() throws Exception {
        mvc.perform(search().param("q", "a".repeat(81))).andExpect(status().isBadRequest());
        mvc.perform(search().param("q", "  " + "a".repeat(80) + "  ")).andExpect(status().isOk());
    }

    @Test
    void a7_noMatchesHasZeroTotalAndZeroPages() throws Exception {
        JsonNode body = ok(search().param("q", "zzz-no-such-product"));
        assertThat(ids(body)).isEmpty();
        assertThat(body.get("total").asLong()).isZero();
        assertThat(body.get("totalPages").asLong()).isZero();
    }

    @Test
    void boundaryPageAndSizeAreAccepted() throws Exception {
        JsonNode lastAllowed = ok(search().param("page", "1000").param("size", "100"));
        assertThat(ids(lastAllowed)).isEmpty(); // beyond data, but valid
        assertThat(lastAllowed.get("total").asLong()).isEqualTo(ok(search()).get("total").asLong());
        assertThat(ids(ok(search().param("size", "1")))).hasSize(1);
    }

    @Test
    void defaultsAndBlankQueryMatchAllActiveProducts() throws Exception {
        JsonNode body = ok(search().param("q", "   "));
        // 50,000 generated rows of which every 17th is inactive (2,942) + 6 active fixtures.
        assertThat(body.get("total").asLong()).isEqualTo(50_000 - 2_942 + 6);
        assertThat(body.get("page").asInt()).isZero();
        assertThat(body.get("size").asInt()).isEqualTo(20);
        assertThat(ids(body)).hasSize(20).first().isEqualTo("FIX-005"); // "a+b adapter" sorts first
    }

    @Test
    void sortIsNameKeyThenIdAcrossPages() throws Exception {
        List<String> all = new ArrayList<>();
        for (int page = 0; page < 3; page++) {
            all.addAll(ids(ok(search().param("q", "item 00").param("size", "50").param("page", String.valueOf(page)))));
        }
        assertThat(all).hasSize(150).doesNotHaveDuplicates();
        assertThat(all).isSorted(); // generated ids P000000.. sort the same as their "item 000000.." names
    }
}
