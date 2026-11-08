package ru.reviewparser.parser;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Достаёт ID книги ЛитРес из ссылки.
 * <pre>
 * https://www.litres.ru/book/den-simmons/giperion-125226/  -> 125226
 * https://www.litres.ru/audiobook/x/y-12345/?lfrom=1       -> 12345
 * 125226                                                   -> 125226
 * </pre>
 */
public final class LitresUrlParser {

    private static final Pattern ONLY_ID = Pattern.compile("^\\d+$");
    private static final Pattern URL_ID = Pattern.compile("-(\\d+)/?(?:[?#].*)?$");

    private LitresUrlParser() {
    }

    public static long extractArtId(String url) {
        if (url == null || url.isBlank()) {
            throw new IllegalArgumentException("Ссылка на книгу не указана");
        }
        String value = url.trim();
        if (ONLY_ID.matcher(value).matches()) {
            return Long.parseLong(value);
        }
        Matcher matcher = URL_ID.matcher(value);
        if (matcher.find()) {
            return Long.parseLong(matcher.group(1));
        }
        throw new IllegalArgumentException(
                "Не удалось найти ID книги в ссылке: " + url
                        + ". Пример: https://www.litres.ru/book/den-simmons/giperion-125226/");
    }
}
