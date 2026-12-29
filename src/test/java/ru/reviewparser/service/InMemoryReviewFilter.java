package ru.reviewparser.service;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ForkJoinPool;
import java.util.function.Predicate;

import ru.reviewparser.dto.PageResponse;
import ru.reviewparser.dto.ReviewDto;

/**
 * Прежняя фильтрация в памяти через parallelStream (до переноса в SQL).
 * Нужна для JMH-сравнения и как эталон: SQL должен возвращать те же отзывы.
 */
final class InMemoryReviewFilter {

    private InMemoryReviewFilter() {
    }

    /**
     * Фильтрация, сортировка и пагинация.
     */
    static PageResponse<ReviewDto> apply(List<ReviewDto> reviews, ReviewFilter filter, ForkJoinPool pool) {
        List<ReviewDto> sorted;
        try {
            sorted = pool.submit(() -> reviews.parallelStream()
                    .filter(buildPredicate(filter))
                    .sorted(buildComparator(filter))
                    .toList()).get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Фильтрация прервана", e);
        } catch (ExecutionException e) {
            throw new IllegalStateException("Ошибка фильтрации", e.getCause());
        }

        int total = sorted.size();
        int from = Math.min(filter.page() * filter.size(), total);
        int to = Math.min(from + filter.size(), total);
        int totalPages = (total + filter.size() - 1) / filter.size();
        return new PageResponse<>(sorted.subList(from, to), filter.page(), filter.size(), total, totalPages);
    }

    static Predicate<ReviewDto> buildPredicate(ReviewFilter filter) {
        Predicate<ReviewDto> predicate = review -> true;
        if (filter.artId() != null) {
            predicate = predicate.and(r -> r.artId() == filter.artId());
        }
        if (filter.minRating() != null) {
            predicate = predicate.and(r -> r.rating() != null && r.rating() >= filter.minRating());
        }
        if (filter.maxRating() != null) {
            predicate = predicate.and(r -> r.rating() != null && r.rating() <= filter.maxRating());
        }
        if (filter.author() != null && !filter.author().isBlank()) {
            String author = filter.author().toLowerCase(Locale.ROOT);
            predicate = predicate.and(r -> r.author() != null && r.author().toLowerCase(Locale.ROOT).contains(author));
        }
        return predicate;
    }

    static Comparator<ReviewDto> buildComparator(ReviewFilter filter) {
        Comparator<ReviewDto> comparator = switch (filter.sortBy()) {
            case "rating" -> Comparator.comparing(ReviewDto::rating, Comparator.nullsFirst(Comparator.naturalOrder()));
            case "author" -> Comparator.comparing(r -> r.author() == null ? "" : r.author().toLowerCase(Locale.ROOT));
            default -> Comparator.comparing(ReviewDto::publishedAt, Comparator.nullsFirst(Comparator.naturalOrder()));
        };
        if ("desc".equals(filter.order())) {
            comparator = comparator.reversed();
        }
        // стабильный порядок при равных значениях
        Comparator<ReviewDto> byId = Comparator.comparing(ReviewDto::id);
        return comparator.thenComparing("desc".equals(filter.order()) ? byId.reversed() : byId);
    }
}
