package com.codewalnut.catalog;

import static org.springframework.data.mongodb.core.query.Criteria.where;

import java.util.Map;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;

/** Active flags exactly as seeded by data/seed.js. */
final class Fixtures {
    static final Map<String, Boolean> SEEDED_ACTIVE = Map.of(
            "FIX-001", true, "FIX-002", true, "FIX-003", true, "FIX-004", false,
            "FIX-005", true, "FIX-006", true, "FIX-007", true);

    private Fixtures() {}

    static void restore(MongoTemplate mongo) {
        SEEDED_ACTIVE.forEach((id, active) ->
                mongo.updateFirst(Query.query(where("_id").is(id)), Update.update("active", active), "products"));
    }
}
