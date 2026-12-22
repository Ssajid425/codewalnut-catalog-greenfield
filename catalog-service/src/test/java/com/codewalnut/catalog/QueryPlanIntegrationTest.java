package com.codewalnut.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import com.mongodb.ExplainVerbosity;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.bson.Document;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;

/**
 * A8: explain("executionStats") of the exact Query the service sends, on the 50,007-document seed.
 * Proves filtering, sorting and limiting happen inside MongoDB via the intended index, with no
 * collection scan, no in-memory sort, and only one page of documents fetched.
 */
class QueryPlanIntegrationTest extends MongoIntegrationTest {
    @Autowired MongoTemplate mongo;

    private Document explain(Query query) {
        return mongo.getCollection(CatalogService.PRODUCTS).find(query.getQueryObject())
                .projection(query.getFieldsObject()).sort(query.getSortObject())
                .skip((int) query.getSkip()).limit(query.getLimit())
                .explain(ExplainVerbosity.EXECUTION_STATS);
    }

    private static void collect(Object node, String key, List<String> out) {
        if (node instanceof Map<?, ?> map) {
            map.forEach((k, v) -> {
                if (key.equals(k) && v instanceof String s) out.add(s);
                collect(v, key, out);
            });
        } else if (node instanceof List<?> list) {
            list.forEach(v -> collect(v, key, out));
        }
    }

    private static List<String> values(Object node, String key) {
        List<String> out = new ArrayList<>();
        collect(node, key, out);
        return out;
    }

    @ParameterizedTest(name = "q=''{0}'' category=''{1}'' page={2} size={3}")
    @CsvSource({
            "'',      '',     0, 20, active_nameKey_id",           // broadest query: all 47,064 active products
            "'',      TOOLS,  0, 20, active_category_nameKey_id",
            "item 0,  TOOLS,  0, 20, active_category_nameKey_id",  // benchmark query
            "alpha,   '',     0, 20, active_nameKey_id",
            "'',      '',    50, 20, active_nameKey_id"})          // later page: skip still happens on index keys
    void searchUsesIndexWithoutCollectionScanOrInMemorySort(String q, String category, int page, int size, String index) {
        SearchCriteria criteria = SearchCriteria.of(q, category, page, size);
        Document plan = explain(CatalogService.pageQuery(criteria));

        Object winningPlan = ((Document) plan.get("queryPlanner")).get("winningPlan");
        List<String> stages = values(winningPlan, "stage");
        assertThat(stages).contains("IXSCAN").doesNotContain("COLLSCAN", "SORT");
        assertThat(values(winningPlan, "indexName")).containsOnly(index);

        Document stats = (Document) plan.get("executionStats");
        long returned = ((Number) stats.get("nReturned")).longValue();
        long docsExamined = ((Number) stats.get("totalDocsExamined")).longValue();
        long keysExamined = ((Number) stats.get("totalKeysExamined")).longValue();
        long matching = mongo.count(Query.query(CatalogService.filter(criteria)), Product.class);
        assertThat(returned).isEqualTo(Math.max(0, Math.min(size, matching - criteria.skip())));
        // Only the returned page is fetched from the collection; skipped entries cost index keys only.
        assertThat(docsExamined).isLessThanOrEqualTo(size);
        assertThat(keysExamined).isLessThanOrEqualTo(criteria.skip() + size + 1);
    }
}
