package com.codewalnut.catalog;

import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.Sort.Direction;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.index.IndexOperations;

/**
 * Indexes match the two query shapes exactly (equality fields first, then the sort fields), so MongoDB
 * can use tight bounds for the prefix range and return documents already sorted, with no in-memory
 * SORT stage and with count answered by a COUNT_SCAN. Creation is idempotent.
 */
@Configuration
public class IndexConfig {
    static final String BY_NAME = "active_nameKey_id";
    static final String BY_CATEGORY_NAME = "active_category_nameKey_id";

    @Bean
    ApplicationRunner ensureSearchIndexes(MongoTemplate mongo) {
        return args -> {
            IndexOperations ops = mongo.indexOps(Product.class);
            // {active:true} [+ nameKey range], sort nameKey,_id
            ops.ensureIndex(new Index().on("active", Direction.ASC).on("nameKey", Direction.ASC)
                    .on("_id", Direction.ASC).named(BY_NAME));
            // {active:true, category:X} [+ nameKey range], sort nameKey,_id
            ops.ensureIndex(new Index().on("active", Direction.ASC).on("category", Direction.ASC)
                    .on("nameKey", Direction.ASC).on("_id", Direction.ASC).named(BY_CATEGORY_NAME));
        };
    }
}
