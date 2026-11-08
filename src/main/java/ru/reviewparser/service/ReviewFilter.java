package ru.reviewparser.service;

import java.util.Locale;
import java.util.Set;

/**
 * Параметры фильтрации, сортировки и пагинации для /answer.
 */
public record ReviewFilter(
        Long artId,
        Integer minRating,
        Integer maxRating,
        String author,
        String sortBy,
        String order,
        int page,
        int size) {

    private static final Set<String> SORT_FIELDS = Set.of("date", "rating", "author");

    public ReviewFilter {
        sortBy = sortBy == null ? "date" : sortBy.toLowerCase(Locale.ROOT);
        order = order == null ? "desc" : order.toLowerCase(Locale.ROOT);
        if (!SORT_FIELDS.contains(sortBy)) {
            throw new IllegalArgumentException("Неизвестное поле сортировки: " + sortBy
                    + ". Доступно: date, rating, author");
        }
        if (!order.equals("asc") && !order.equals("desc")) {
            throw new IllegalArgumentException("order должен быть asc или desc");
        }
        if (page < 0 || size < 1 || size > 100) {
            throw new IllegalArgumentException("page должен быть >= 0, size — от 1 до 100");
        }
    }
}
