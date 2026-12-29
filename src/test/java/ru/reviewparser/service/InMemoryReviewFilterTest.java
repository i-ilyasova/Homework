package ru.reviewparser.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ForkJoinPool;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import ru.reviewparser.dto.PageResponse;
import ru.reviewparser.dto.ReviewDto;

class InMemoryReviewFilterTest {

    private static final ForkJoinPool POOL = new ForkJoinPool(4);

    private static final List<ReviewDto> REVIEWS = List.of(
            review(1, 10L, "Анна", 5, "2024-01-10"),
            review(2, 10L, "Борис", 2, "2023-05-01"),
            review(3, 20L, "анна К.", 4, "2025-02-15"),
            review(4, 20L, "Глеб", null, "2022-12-31"),
            review(5, 10L, "Дарья", 3, "2024-08-20"));

    @AfterAll
    static void shutdown() {
        POOL.shutdown();
    }

    @Test
    void filtersByRatingRange() {
        PageResponse<ReviewDto> page = apply(new ReviewFilter(null, 3, 4, null, "rating", "desc", 0, 10));
        assertThat(page.items()).extracting(ReviewDto::id).containsExactly(3L, 5L);
    }

    @Test
    void filtersByBookAndAuthorIgnoringCase() {
        assertThat(apply(new ReviewFilter(10L, null, null, null, "date", "asc", 0, 10)).items())
                .extracting(ReviewDto::id).containsExactly(2L, 1L, 5L);
        assertThat(apply(new ReviewFilter(null, null, null, "АННА", "date", "asc", 0, 10)).items())
                .extracting(ReviewDto::id).containsExactly(1L, 3L);
    }

    @Test
    void sortsAndPaginates() {
        PageResponse<ReviewDto> first = apply(new ReviewFilter(null, null, null, null, "author", "asc", 0, 2));
        assertThat(first.items()).extracting(ReviewDto::id).containsExactly(1L, 3L);
        assertThat(first.totalElements()).isEqualTo(5);
        assertThat(first.totalPages()).isEqualTo(3);

        PageResponse<ReviewDto> last = apply(new ReviewFilter(null, null, null, null, "author", "asc", 2, 2));
        assertThat(last.items()).extracting(ReviewDto::id).containsExactly(5L);
    }

    @Test
    void parallelResultMatchesSequential() {
        List<ReviewDto> many = new ArrayList<>();
        for (int i = 0; i < 20_000; i++) {
            many.add(review(i, (long) (i % 7), "user" + (i % 13), i % 6 == 0 ? null : i % 5 + 1, "2024-01-01"));
        }
        ReviewFilter filter = new ReviewFilter(null, 3, null, null, "rating", "desc", 0, 100);
        List<ReviewDto> expected = many.stream()
                .filter(InMemoryReviewFilter.buildPredicate(filter))
                .sorted(InMemoryReviewFilter.buildComparator(filter))
                .limit(100)
                .toList();
        assertThat(InMemoryReviewFilter.apply(many, filter, POOL).items()).isEqualTo(expected);
    }

    @Test
    void validatesParameters() {
        assertThatThrownBy(() -> new ReviewFilter(null, null, null, null, "unknown", "desc", 0, 10))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ReviewFilter(null, null, null, null, "date", "desc", 0, 1000))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static PageResponse<ReviewDto> apply(ReviewFilter filter) {
        return InMemoryReviewFilter.apply(REVIEWS, filter, POOL);
    }

    private static ReviewDto review(long id, Long artId, String author, Integer rating, String date) {
        return new ReviewDto(id, artId, author, rating, "Отзыв " + id, LocalDate.parse(date).atTime(12, 0));
    }
}
