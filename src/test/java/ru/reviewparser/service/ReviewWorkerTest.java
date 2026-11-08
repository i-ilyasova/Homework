package ru.reviewparser.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Queue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import ru.reviewparser.client.SourceReview;
import ru.reviewparser.entity.ReviewEntity;

class ReviewWorkerTest {

    @Test
    void severalThreadsProcessQueueAndStopOnPoisonPill() throws InterruptedException {
        int workers = 4;
        int reviews = 1_000;
        BlockingQueue<SourceReview> input = new LinkedBlockingQueue<>(50);
        Queue<ReviewEntity> output = new ConcurrentLinkedQueue<>();
        CountDownLatch done = new CountDownLatch(workers);

        for (int i = 0; i < workers; i++) {
            new Thread(new ReviewWorker(1, input, output, done), "test-worker-" + i).start();
        }
        for (int i = 0; i < reviews; i++) {
            input.put(new SourceReview("id-" + i, "<p>Отзыв " + i + "</p>", "user", i % 5 + 1,
                    "2024-01-01T10:00:00"));
        }
        input.put(new SourceReview("empty", "<p> </p>", "user", 5, null)); // пустой — пропускается
        for (int i = 0; i < workers; i++) {
            input.put(ReviewWorker.POISON_PILL);
        }

        assertThat(done.await(10, TimeUnit.SECONDS)).isTrue();
        assertThat(output).hasSize(reviews);
        assertThat(output).extracting(ReviewEntity::getExternalId).doesNotHaveDuplicates();
        assertThat(output.peek().getText()).startsWith("Отзыв ");
    }
}
