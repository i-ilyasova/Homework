package ru.reviewparser.storage;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.reviewparser.dto.ReviewDto;

class FileReviewStorageTest {

    private final ObjectMapper mapper = JsonMapper.builder().findAndAddModules().build();

    @TempDir
    Path tempDir;

    @Test
    void concurrentAppendsDoNotLoseOrCorruptLines() throws Exception {
        FileReviewStorage storage = new FileReviewStorage(tempDir.resolve("sub/reviews.jsonl"), mapper);
        int threads = 8;
        int perThread = 50;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);

        for (int t = 0; t < threads; t++) {
            int threadNo = t;
            pool.submit(() -> {
                start.await(); // все потоки стартуют одновременно
                List<ReviewDto> batch = new ArrayList<>();
                for (int i = 0; i < perThread; i++) {
                    batch.add(review(threadNo * 1000L + i));
                }
                storage.appendAll(batch);
                return null;
            });
        }
        start.countDown();
        pool.shutdown();
        assertThat(pool.awaitTermination(10, TimeUnit.SECONDS)).isTrue();

        List<String> lines = storage.readAll();
        assertThat(lines).hasSize(threads * perThread);
        // каждая строка — целый JSON-объект, строки разных потоков не перемешались
        for (String line : lines) {
            assertThat(mapper.readValue(line, ReviewDto.class).text()).startsWith("Текст ");
        }
    }

    @Test
    void emptyWhenFileMissing() {
        FileReviewStorage storage = new FileReviewStorage(tempDir.resolve("none.jsonl"), mapper);
        assertThat(storage.readAll()).isEmpty();
    }

    private static ReviewDto review(long id) {
        return new ReviewDto(id, 1, "Автор", 5, "Текст " + id, LocalDateTime.of(2024, 1, 1, 0, 0));
    }
}
