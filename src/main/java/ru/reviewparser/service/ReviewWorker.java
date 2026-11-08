package ru.reviewparser.service;

import java.util.Queue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CountDownLatch;

import ru.reviewparser.client.SourceReview;
import ru.reviewparser.entity.ReviewEntity;
import ru.reviewparser.parser.ReviewTextCleaner;

/**
 * Потребитель в схеме «производитель — потребитель».
 * <p>
 * Запускается как обычный {@link Thread} с этим {@link Runnable}: забирает
 * сырые отзывы из {@link BlockingQueue}, очищает HTML и складывает результат
 * в потокобезопасную очередь. Признак конца работы — «ядовитая пилюля»
 * {@link #POISON_PILL}. По завершении уменьшает {@link CountDownLatch}.
 */
public class ReviewWorker implements Runnable {

    public static final SourceReview POISON_PILL = new SourceReview("__poison__", "", "", null, null);

    private final long artId;
    private final BlockingQueue<SourceReview> input;
    private final Queue<ReviewEntity> output;
    private final CountDownLatch finished;

    public ReviewWorker(long artId,
                        BlockingQueue<SourceReview> input,
                        Queue<ReviewEntity> output,
                        CountDownLatch finished) {
        this.artId = artId;
        this.input = input;
        this.output = output;
        this.finished = finished;
    }

    @Override
    public void run() {
        try {
            while (true) {
                SourceReview raw = input.take();
                if (raw == POISON_PILL) {
                    return;
                }
                String text = ReviewTextCleaner.toPlainText(raw.htmlText());
                if (text.isBlank()) {
                    continue;
                }
                output.add(new ReviewEntity(
                        raw.externalId(),
                        artId,
                        raw.authorName(),
                        raw.rating(),
                        text,
                        ReviewTextCleaner.parseDate(raw.createdAt())));
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            finished.countDown();
        }
    }
}
