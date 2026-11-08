package ru.reviewparser.parser;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class LitresUrlParserTest {

    @ParameterizedTest
    @CsvSource({
            "https://www.litres.ru/book/den-simmons/giperion-125226/, 125226",
            "https://www.litres.ru/book/den-simmons/giperion-125226, 125226",
            "https://www.litres.ru/audiobook/x/y-12345/?lfrom=1, 12345",
            "litres.ru/book/dzhordzh-oruell/1984-129098/#reviews, 129098",
            "125226, 125226"
    })
    void extractsArtId(String url, long expected) {
        assertThat(LitresUrlParser.extractArtId(url)).isEqualTo(expected);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "https://www.litres.ru/", "просто текст"})
    void rejectsUrlWithoutId(String url) {
        assertThatThrownBy(() -> LitresUrlParser.extractArtId(url))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
