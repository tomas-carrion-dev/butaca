package com.butaca.core.catalog.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class SearchTextTest {

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            quoteCharacter = '"',
            value = {
                "VALCÁRCEL   | %valcarcel%",
                "Ñandú       | %nandu%",
                "İstanbul    | %istanbul%",
                "\"  jazz  trio \" | %jazz trio%",
                "100%        | %100\\%%",
                "a_b         | %a\\_b%",
                "a\\b        | %a\\\\b%",
                "\" \"       | %%",
            })
    void writesThePatternOfASearch(String search, String pattern) {
        assertThat(SearchText.patternOf(search)).isEqualTo(pattern);
    }
}
