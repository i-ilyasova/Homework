package ru.reviewparser.service;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ForkJoinPool;
import java.util.function.Predicate;

import org.springframework.stereotype.Service;
import ru.reviewparser.dto.PageResponse;
import ru.reviewparser.dto.ReviewDto;
import ru.reviewparser.repository.ReviewRepository;

/**
 * Выборка отзывов из H2 с фильтрацией и сортировкой через parallelStream.
 * <p>
 * parallelStream запускается внутри собственного {@link ForkJoinPool}
 * (задача, отправленная в пул, выполняет параллельный стрим на его потоках).
 */
@Service
public class ReviewQueryService {

    private final ReviewRepository reviewRepository;
    private final ForkJoinPool filterPool;

    public ReviewQueryService(ReviewRepository reviewRepository, ForkJoinPool filterPool) {
        this.reviewRepository = reviewRepository;
        this.filterPool = filterPool;
    }

    public PageResponse<ReviewDto> find(ReviewFilter filter) {
        List<ReviewDto> all = reviewRepository.findAll().stream()
                .map(ReviewDto::from)
                .toList();
        return apply(all, filter, filterPool);
    }

    /**
     * Фильтрация, сортировка и пагинация — отдельно от БД, чтобы удобно тестировать.
     */
    public static PageResponse<ReviewDto> apply(List<ReviewDto> reviews, ReviewFilter filter, ForkJoinPool pool) {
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
        return comparator.thenComparing(ReviewDto::id);
    }
}
