package com.codewalnut.catalog;

import java.util.Optional;

/**
 * Turns a literal prefix into a half-open range {@code [prefix, upperBound)} so prefix search is a plain
 * index range scan. No regular expression is ever built from user input, so characters such as
 * {@code . * + ^ $ ( [ \} are matched literally.
 *
 * <p>MongoDB compares strings without a collation by their UTF-8 bytes, which is code point order.
 * The upper bound is therefore the prefix with its last code point incremented (carrying past
 * U+10FFFF, skipping the surrogate block). Every string that starts with the prefix sorts inside the
 * range and every string that doesn't sorts outside it.
 */
final class PrefixRange {
    private PrefixRange() {}

    /** @return exclusive upper bound, or empty if there is none (empty prefix or all U+10FFFF). */
    static Optional<String> upperBound(String prefix) {
        int[] codePoints = prefix.codePoints().toArray();
        for (int i = codePoints.length - 1; i >= 0; i--) {
            int next = codePoints[i] + 1;
            if (next >= Character.MIN_SURROGATE && next <= Character.MAX_SURROGATE) {
                next = Character.MAX_SURROGATE + 1;
            }
            if (next <= Character.MAX_CODE_POINT) {
                return Optional.of(new String(codePoints, 0, i) + Character.toString(next));
            }
        }
        return Optional.empty();
    }
}
