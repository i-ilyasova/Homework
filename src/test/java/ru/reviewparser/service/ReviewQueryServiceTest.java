package ru.reviewparser.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ForkJoinPool;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import ru.reviewparser.dto.PageResponse;
import ru.reviewparser.dto.RatingCount;
import ru.reviewparser.dto.ReviewDto;
import ru.reviewparser.entity.ReviewEntity;
import ru.reviewparser.repository.ReviewRepository;

/**
 * SQL-выборка должна возвращать то же самое, что прежняя фильтрация в памяти.
 */
@DataJpaTest
@Import(ReviewQueryService.class)
class ReviewQueryServiceTest {

    @Autowired
    private ReviewRepository reviewRepository;
    @Autowired
    private ReviewQueryService queryService;

    private List<ReviewDto> all;

    @BeforeEach
    void fill() {
        Random random = new Random(42);
        String[] authors = {"Анна", "анна К.", "Борис", "100% читатель", "user_1", "user1", "Восторг!"};
        List<ReviewEntity> reviews = new ArrayList<>();
        for (int i = 0; i < 300; i++) {
            Integer rating = random.nextInt(6) == 0 ? null : random.nextInt(5) + 1;
            LocalDateTime date = random.nextInt(10) == 0 ? null
                    : LocalDateTime.of(2024, 1, 1, 0, 0).plusDays(random.nextInt(60));
            reviews.add(new ReviewEntity("r" + i, (long) (i % 3), authors[i % authors.length], rating,
                    "Отзыв " + i, date));
        }
        all = reviewRepository.saveAll(reviews).stream().map(ReviewDto::from).toList();
    }

    @Test
    void sqlMatchesInMemoryFilter() {
        ForkJoinPool pool = new ForkJoinPool(2);
        try {
            for (String author : new String[] {null, " ", "АННА", "%", "_", "!", "нет такого"}) {
                for (String sortBy : List.of("date", "rating", "author")) {
                    for (String order : List.of("asc", "desc")) {
                        for (int page : new int[] {0, 1, 50}) {
                            for (Long artId : new Long[] {null, 1L}) {
                                assertSame(new ReviewFilter(artId, null, null, author, sortBy, order, page, 7), pool);
                                assertSame(new ReviewFilter(artId, 2, 4, author, sortBy, order, page, 7), pool);
                            }
                        }
                    }
                }
            }
        } finally {
            pool.shutdown();
        }
    }

    @Test
    void countsRatingsOfBook() {
        List<RatingCount> ratings = queryService.countRatings(1);
        assertThat(ratings).extracting(RatingCount::rating).containsExactly(null, 1, 2, 3, 4, 5);
        assertThat(ratings).extracting(RatingCount::count).allMatch(count -> count > 0);
        assertThat(ratings.stream().mapToLong(RatingCount::count).sum()).isEqualTo(100);
        assertThat(queryService.countRatings(404)).isEmpty();
    }

    private void assertSame(ReviewFilter filter, ForkJoinPool pool) {
        PageResponse<ReviewDto> expected = InMemoryReviewFilter.apply(all, filter, pool);
        assertThat(queryService.find(filter)).as(filter.toString()).isEqualTo(expected);
    }
}
