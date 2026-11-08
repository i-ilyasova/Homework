package ru.reviewparser.parser;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

/**
 * Превращает HTML отзыва в обычный текст (абзацы разделяются пустой строкой)
 * и разбирает дату.
 */
public final class ReviewTextCleaner {

    private ReviewTextCleaner() {
    }

    public static String toPlainText(String html) {
        if (html == null || html.isBlank()) {
            return "";
        }
        Document document = Jsoup.parseBodyFragment(html);
        StringBuilder text = new StringBuilder();
        if (document.body().select("p").isEmpty()) {
            return document.body().text().trim();
        }
        for (Element paragraph : document.body().select("p")) {
            String line = paragraph.text().trim();
            if (!line.isEmpty()) {
                if (!text.isEmpty()) {
                    text.append("\n\n");
                }
                text.append(line);
            }
        }
        return text.toString();
    }

    public static LocalDateTime parseDate(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return LocalDateTime.parse(value);
        } catch (DateTimeParseException ignored) {
            // пробуем формат со смещением часового пояса
        }
        try {
            return OffsetDateTime.parse(value).toLocalDateTime();
        } catch (DateTimeParseException ignored) {
            return null;
        }
    }
}
