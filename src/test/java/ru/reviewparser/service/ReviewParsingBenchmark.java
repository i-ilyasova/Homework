package ru.reviewparser.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Queue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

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
import org.openjdk.jmh.annotations.Warmup;
import ru.reviewparser.client.SourceReview;
import ru.reviewparser.entity.ReviewEntity;

/**
 * Разбор «сырых» отзывов (очистка HTML через Jsoup + дата) четырьмя способами:
 * цикл for, Stream, parallelStream и схема из проекта — BlockingQueue + потоки-воркеры.
 */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MILLISECONDS)
@Warmup(iterations = 3, time = 1)
@Measurement(iterations = 10, time = 1)
@Fork(value = 1, jvmArgs = {"-Xms2g", "-Xmx2g"})
public class ReviewParsingBenchmark {

    private static final int WORKERS = 4;

    @Param({"1000", "10000"})
    private int size;

    private List<SourceReview> reviews;

    @Setup
    public void setUp() {
        reviews = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            reviews.add(new SourceReview("id-" + i,
                    "<p>Отзыв номер " + i + ": книга <b>понравилась</b>, сюжет держит до конца.</p>"
                            + "<p>Второй абзац с <i>разметкой</i> и ссылкой <a href=\"#\">на автора</a>.</p>",
                    "Читатель " + i % 50, i % 5 + 1, "2024-03-15T12:40:11+03:00"));
        }
    }

    @Benchmark
    public List<ReviewEntity> forLoop() {
        List<ReviewEntity> result = new ArrayList<>(reviews.size());
        for (SourceReview raw : reviews) {
            ReviewEntity review = ReviewWorker.toEntity(1, raw);
            if (review != null) {
                result.add(review);
            }
        }
        return result;
    }

    @Benchmark
    public List<ReviewEntity> stream() {
        return reviews.stream()
                .map(raw -> ReviewWorker.toEntity(1, raw))
                .filter(Objects::nonNull)
                .toList();
    }

    @Benchmark
    public List<ReviewEntity> parallelStream() {
        return reviews.parallelStream()
                .map(raw -> ReviewWorker.toEntity(1, raw))
                .filter(Objects::nonNull)
                .toList();
    }

    /** Как в BookParseJob: производитель кладёт отзывы в очередь, воркеры разбирают. */
    @Benchmark
    public Queue<ReviewEntity> blockingQueueWorkers() throws InterruptedException {
        BlockingQueue<SourceReview> input = new LinkedBlockingQueue<>(100);
        Queue<ReviewEntity> output = new ConcurrentLinkedQueue<>();
        CountDownLatch done = new CountDownLatch(WORKERS);
        for (int i = 0; i < WORKERS; i++) {
            new Thread(new ReviewWorker(1, input, output, done)).start();
        }
        for (SourceReview raw : reviews) {
            input.put(raw);
        }
        for (int i = 0; i < WORKERS; i++) {
            input.put(ReviewWorker.POISON_PILL);
        }
        done.await();
        return output;
    }
}
