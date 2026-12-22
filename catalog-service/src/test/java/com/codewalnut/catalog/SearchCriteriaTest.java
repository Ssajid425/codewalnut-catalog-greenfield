package com.codewalnut.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class SearchCriteriaTest {

    @Test
    void trimsAndLowercasesQuery() {
        assertThat(SearchCriteria.of(" ALPHA ", "", 0, 20).prefix()).isEqualTo("alpha");
    }

    @Test
    void lowercasingIgnoresDefaultLocale() {
        Locale original = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR")); // Turkish: "I".toLowerCase() would be dotless "ı"
            assertThat(SearchCriteria.of("ITEM", "", 0, 20).prefix()).isEqualTo("item");
        } finally {
            Locale.setDefault(original);
        }
    }

    @Test
    void nullAndBlankQueryMeanNoPrefix() {
        assertThat(SearchCriteria.of(null, null, 0, 20).prefix()).isEmpty();
        assertThat(SearchCriteria.of("   ", "  ", 0, 20).prefix()).isEmpty();
        assertThat(SearchCriteria.of("   ", "  ", 0, 20).category()).isNull();
    }

    @Test
    void queryLengthIsCheckedAfterTrim() {
        assertThat(SearchCriteria.of("   " + "x".repeat(80) + "   ", "", 0, 20).prefix()).hasSize(80);
        assertThatThrownBy(() -> SearchCriteria.of("x".repeat(81), "", 0, 20))
                .isInstanceOf(InvalidSearchException.class).hasMessageContaining("q");
    }

    @Test
    void queryLengthCountsCharactersNotUtf16Units() {
        String emoji = "\uD83D\uDD27"; // one character, two UTF-16 code units
        assertThat(SearchCriteria.of(emoji.repeat(80), "", 0, 20).prefix()).isEqualTo(emoji.repeat(80));
    }

    @Test
    void categoryIsTrimmedAndCaseSensitive() {
        assertThat(SearchCriteria.of("", " OFFICE ", 0, 20).category()).isEqualTo(Category.OFFICE);
        assertThatThrownBy(() -> SearchCriteria.of("", "office", 0, 20)).isInstanceOf(InvalidSearchException.class);
        assertThatThrownBy(() -> SearchCriteria.of("", "TO", 0, 20)).isInstanceOf(InvalidSearchException.class);
    }

    @ParameterizedTest
    @CsvSource({"-1,20", "1001,20", "0,0", "0,101", "-5,-5"})
    void rejectsOutOfRangePaging(int page, int size) {
        assertThatThrownBy(() -> SearchCriteria.of("", "", page, size)).isInstanceOf(InvalidSearchException.class);
    }

    @ParameterizedTest
    @CsvSource({"0,1", "1000,100", "1000,1", "0,100"})
    void acceptsBoundaryPaging(int page, int size) {
        SearchCriteria c = SearchCriteria.of("", "", page, size);
        assertThat(c.skip()).isEqualTo((long) page * size);
    }

    @ParameterizedTest
    @CsvSource({"0,20,0", "1,20,1", "20,20,1", "21,20,2", "3,2,2", "47064,20,2354"})
    void totalPagesIsCeilingAndZeroWhenEmpty(long total, int size, long expected) {
        assertThat(SearchCriteria.totalPages(total, size)).isEqualTo(expected);
    }
}
