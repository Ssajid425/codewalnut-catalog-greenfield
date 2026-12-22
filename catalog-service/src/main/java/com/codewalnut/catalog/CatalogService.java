package com.codewalnut.catalog;

import static org.springframework.data.mongodb.core.query.Criteria.where;

import com.mongodb.client.result.UpdateResult;
import java.util.List;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

@Service
public class CatalogService {
    /** nameKey, then _id: deterministic order even for duplicate names (FIX-001 / FIX-002). */
    static final Sort SORT = Sort.by(Sort.Order.asc("nameKey"), Sort.Order.asc("_id"));
    static final String PRODUCTS = "products";

    private final MongoTemplate mongo;
    public CatalogService(MongoTemplate mongo) { this.mongo = mongo; }

    public SearchResponse search(String q, String category, int page, int size) {
        SearchCriteria criteria = SearchCriteria.of(q, category, page, size);

        // Exact count of all matching active documents (before pagination), answered from the index.
        long total = mongo.count(Query.query(filter(criteria)), Product.class);
        List<SearchResponse.ProductView> items = List.of();
        if (criteria.skip() < total) {
            // Projected straight into the public DTO: internal fields (nameKey, active) are never read or exposed.
            items = mongo.find(pageQuery(criteria), SearchResponse.ProductView.class, PRODUCTS);
        }
        return new SearchResponse(items, criteria.page(), criteria.size(), total,
                SearchCriteria.totalPages(total, criteria.size()));
    }

    /** Filter, sort, skip, limit and projection are all executed by MongoDB. */
    static Query pageQuery(SearchCriteria criteria) {
        Query query = Query.query(filter(criteria)).with(SORT).skip(criteria.skip()).limit(criteria.size());
        query.fields().include("name", "category", "priceCents");
        return query;
    }

    /** active=true AND [category = X] AND [prefix <= nameKey < upperBound(prefix)] */
    static Criteria filter(SearchCriteria criteria) {
        Criteria filter = where("active").is(true);
        if (criteria.category() != null) {
            filter.and("category").is(criteria.category().name());
        }
        if (!criteria.prefix().isEmpty()) {
            Criteria nameKey = filter.and("nameKey").gte(criteria.prefix());
            PrefixRange.upperBound(criteria.prefix()).ifPresent(nameKey::lt);
        }
        return filter;
    }

    /** @throws ProductNotFoundException if no product has this id */
    public void setVisibility(String id, boolean active) {
        UpdateResult result = mongo.updateFirst(Query.query(where("_id").is(id)), Update.update("active", active), Product.class);
        if (result.getMatchedCount() == 0) {
            throw new ProductNotFoundException();
        }
    }

    public static class ProductNotFoundException extends RuntimeException {
        public ProductNotFoundException() { super("Product not found"); }
    }
}
