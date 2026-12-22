package com.codewalnut.catalog;

import java.util.Locale;

/**
 * Validated, normalized search input. Pure logic: no Spring, no Mongo.
 *
 * @param prefix   trimmed, Locale.ROOT-lowercased literal prefix for {@code nameKey}; empty = match all
 * @param category exact category filter, or {@code null} for all categories
 */
public record SearchCriteria(String prefix, Category category, int page, int size) {
    public static final int MAX_QUERY_LENGTH = 80;
    public static final int MAX_PAGE = 1000;
    public static final int MIN_SIZE = 1;
    public static final int MAX_SIZE = 100;

    public static SearchCriteria of(String q, String category, int page, int size) {
        String query = q == null ? "" : q.trim();
        if (query.codePointCount(0, query.length()) > MAX_QUERY_LENGTH) {
            throw new InvalidSearchException("q must be at most " + MAX_QUERY_LENGTH + " characters");
        }
        String categoryValue = category == null ? "" : category.trim();
        Category parsedCategory = null;
        if (!categoryValue.isEmpty()) {
            parsedCategory = Category.parse(categoryValue).orElseThrow(() ->
                    new InvalidSearchException("category must be one of TOOLS, OFFICE, ELECTRONICS"));
        }
        if (page < 0 || page > MAX_PAGE) {
            throw new InvalidSearchException("page must be between 0 and " + MAX_PAGE);
        }
        if (size < MIN_SIZE || size > MAX_SIZE) {
            throw new InvalidSearchException("size must be between " + MIN_SIZE + " and " + MAX_SIZE);
        }
        return new SearchCriteria(query.toLowerCase(Locale.ROOT), parsedCategory, page, size);
    }

    public long skip() { return (long) page * size; }

    public static long totalPages(long total, int size) {
        return total == 0 ? 0 : (total + size - 1) / size;
    }
}
