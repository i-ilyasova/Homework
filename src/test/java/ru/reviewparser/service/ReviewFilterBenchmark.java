package ru.reviewparser.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.TearDown;
import org.openjdk.jmh.annotations.Warmup;
import ru.reviewparser.dto.PageResponse;
import ru.reviewparser.dto.ReviewDto;

/**
 * Фильтрация и сортировка отзывов для /answer: for, Stream, parallelStream в общем пуле
 * и parallelStream в собственном ForkJoinPool (как было до переноса в SQL).
 */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MICROSECONDS)
@Warmup(iterations = 3, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(value = 1, jvmArgs = {"-Xms2g", "-Xmx2g"})
public class ReviewFilterBenchmark {

    @Param({"10000", "100000"})
    private int size;

    private List<ReviewDto> reviews;
    private ReviewFilter filter;
    private Predicate<ReviewDto> predicate;
    private Comparator<ReviewDto> comparator;
    private ForkJoinPool filterPool;

    @Setup
    public void setUp() {
        Random random = new Random(42);
        reviews = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            reviews.add(new ReviewDto((long) i, 1001 + i % 20, "Читатель " + random.nextInt(500),
                    random.nextInt(5) + 1, "Текст отзыва " + i,
                    LocalDateTime.of(2015, 1, 1, 0, 0).plusMinutes(random.nextInt(5_000_000))));
        }
        filter = new ReviewFilter(null, 4, null, "читатель 1", "date", "desc", 0, 10);
        predicate = InMemoryReviewFilter.buildPredicate(filter);
        comparator = InMemoryReviewFilter.buildComparator(filter);
        filterPool = new ForkJoinPool(4);
    }

    @TearDown
    public void tearDown() {
        filterPool.shutdown();
    }

    @Benchmark
    public List<ReviewDto> forLoop() {
        List<ReviewDto> result = new ArrayList<>();
        for (ReviewDto review : reviews) {
            if (predicate.test(review)) {
                result.add(review);
            }
        }
        result.sort(comparator);
        return result;
    }

    @Benchmark
    public List<ReviewDto> stream() {
        return reviews.stream()
                .filter(predicate)
                .sorted(comparator)
                .toList();
    }

    @Benchmark
    public List<ReviewDto> parallelStream() {
        return reviews.parallelStream()
                .filter(predicate)
                .sorted(comparator)
                .toList();
    }

    @Benchmark
    public PageResponse<ReviewDto> parallelStreamCustomPool() {
        return InMemoryReviewFilter.apply(reviews, filter, filterPool);
    }
}
