package ru.reviewparser.parser;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;

class ReviewTextCleanerTest {

    @Test
    void convertsParagraphsToPlainText() {
        String html = "<p>Первый <b>абзац</b>.</p><p></p><p>Второй &laquo;абзац&raquo;</p>";
        assertThat(ReviewTextCleaner.toPlainText(html)).isEqualTo("Первый абзац.\n\nВторой «абзац»");
    }

    @Test
    void handlesTextWithoutParagraphs() {
        assertThat(ReviewTextCleaner.toPlainText("Просто <i>текст</i>")).isEqualTo("Просто текст");
        assertThat(ReviewTextCleaner.toPlainText(null)).isEmpty();
    }

    @Test
    void parsesDates() {
        assertThat(ReviewTextCleaner.parseDate("2008-07-23T11:24:52"))
                .isEqualTo(LocalDateTime.of(2008, 7, 23, 11, 24, 52));
        assertThat(ReviewTextCleaner.parseDate("2026-06-07T23:39:18+03:00"))
                .isEqualTo(LocalDateTime.of(2026, 6, 7, 23, 39, 18));
        assertThat(ReviewTextCleaner.parseDate("вчера")).isNull();
    }
}
