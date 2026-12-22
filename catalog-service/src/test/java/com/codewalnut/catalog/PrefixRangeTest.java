package com.codewalnut.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class PrefixRangeTest {

    @Test
    void upperBoundIncrementsLastCharacter() {
        assertThat(PrefixRange.upperBound("alpha")).contains("alphb");
        assertThat(PrefixRange.upperBound("a+b")).contains("a+c");
        assertThat(PrefixRange.upperBound(".*")).contains(".+");
    }

    @Test
    void upperBoundCarriesOverMaxCodePoint() {
        String max = new String(Character.toChars(Character.MAX_CODE_POINT));
        assertThat(PrefixRange.upperBound("a" + max)).contains("b");
        assertThat(PrefixRange.upperBound(max)).isEmpty();
        assertThat(PrefixRange.upperBound("")).isEmpty();
    }

    @Test
    void upperBoundSkipsSurrogateGap() {
        assertThat(PrefixRange.upperBound("a\uD7FF")).contains("a\uE000");
    }

    /** MongoDB compares strings (without collation) by UTF-8 bytes, i.e. by code point. */
    private static int mongoCompare(String a, String b) {
        return Arrays.compareUnsigned(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void rangeSelectsExactlyTheStringsWithThePrefix() {
        String emoji = "\uD83D\uDD27";
        List<String> keys = List.of("a", "a+b adapter", "a+c", "a+", "ab adapter", "alpha", "alpha drill",
                "alphb", "alph", "b", "", "a\uFFFF", "a" + emoji, "a+b" + emoji, "a+b\uFFFF");
        for (String prefix : List.of("a", "a+b", "alpha", "a+", "alph", emoji, "a" + emoji)) {
            Optional<String> upper = PrefixRange.upperBound(prefix);
            for (String key : keys) {
                boolean inRange = mongoCompare(key, prefix) >= 0
                        && upper.map(u -> mongoCompare(key, u) < 0).orElse(true);
                assertThat(inRange).as("prefix=%s key=%s", prefix, key).isEqualTo(key.startsWith(prefix));
            }
        }
    }
}
