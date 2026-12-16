package ru.reviewparser.service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import io.micrometer.core.instrument.Timer;
import ru.reviewparser.client.ReviewSourceClient;
import ru.reviewparser.client.SourceReview;
import ru.reviewparser.client.SourceReviewPage;
import ru.reviewparser.config.ParserProperties;
import ru.reviewparser.dto.ReviewDto;
import ru.reviewparser.entity.ReviewEntity;
import ru.reviewparser.logging.AsyncFileLogger;
import ru.reviewparser.metrics.ParserMetrics;
import ru.reviewparser.repository.ReviewRepository;
import ru.reviewparser.storage.FileReviewStorage;

/**
 * Задача парсинга одной книги. Выполняется в пуле {@code parserExecutor}.
 *
 * <pre>
 *   поток пула (производитель)         обычные потоки Thread (потребители)
 *   ─────────────────────────          ────────────────────────────────────
 *   скачать страницу 1 ──┐
 *   скачать страницу 2 ──┼──► BlockingQueue ──► ReviewWorker x N ──► ConcurrentLinkedQueue
 *   ...                  ┘                           │
 *   положить N «пилюль»                      CountDownLatch.countDown()
 *   latch.await() ◄──────────────────────────────────┘
 *   сохранить в H2 + файл
 * </pre>
 * Время парсинга и его результат (успех / ошибка / прерывание) уходят в {@link ParserMetrics}.
 */
public class BookParseJob implements Runnable {

    private final long artId;
    private final ReviewSourceClient sourceClient;
    private final ReviewRepository reviewRepository;
    private final FileReviewStorage fileStorage;
    private final AsyncFileLogger fileLogger;
    private final ParserProperties properties;
    private final ParserMetrics metrics;
    private final Runnable onFinish;

    public BookParseJob(long artId,
                        ReviewSourceClient sourceClient,
                        ReviewRepository reviewRepository,
                        FileReviewStorage fileStorage,
                        AsyncFileLogger fileLogger,
                        ParserProperties properties,
                        ParserMetrics metrics,
                        Runnable onFinish) {
        this.artId = artId;
        this.sourceClient = sourceClient;
        this.reviewRepository = reviewRepository;
        this.fileStorage = fileStorage;
        this.fileLogger = fileLogger;
        this.properties = properties;
        this.metrics = metrics;
        this.onFinish = onFinish;
    }

    @Override
    public void run() {
        fileLogger.info("Старт парсинга книги " + artId);
        Timer.Sample timer = metrics.startParsing();
        ParserMetrics.Result result = ParserMetrics.Result.ERROR;
        int workersCount = properties.workersPerBook();
        BlockingQueue<SourceReview> rawQueue = new LinkedBlockingQueue<>(properties.pageSize() * 2);
        Queue<ReviewEntity> parsed = new ConcurrentLinkedQueue<>();
        CountDownLatch workersDone = new CountDownLatch(workersCount);
        List<Thread> workers = new ArrayList<>();

        try {
            for (int i = 1; i <= workersCount; i++) {
                Thread worker = new Thread(
                        new ReviewWorker(artId, rawQueue, parsed, workersDone),
                        "review-worker-" + artId + "-" + i);
                workers.add(worker);
                worker.start();
            }

            int pages = produce(rawQueue);
            for (int i = 0; i < workersCount; i++) {
                rawQueue.put(ReviewWorker.POISON_PILL);
            }
            if (!workersDone.await(2, TimeUnit.MINUTES)) {
                throw new IllegalStateException("Воркеры не успели обработать отзывы");
            }

            List<ReviewDto> saved = saveNew(parsed);
            metrics.reviewsSaved(saved.size());
            fileStorage.appendAll(saved);
            fileLogger.info("Книга " + artId + ": страниц " + pages + ", разобрано " + parsed.size()
                    + ", новых сохранено " + saved.size());
            result = ParserMetrics.Result.SUCCESS;
        } catch (InterruptedException e) {
            result = ParserMetrics.Result.INTERRUPTED;
            Thread.currentThread().interrupt();
            workers.forEach(Thread::interrupt);
            fileLogger.error("Книга " + artId + ": парсинг прерван");
        } catch (RuntimeException e) {
            workers.forEach(Thread::interrupt);
            fileLogger.error("Книга " + artId + ": ошибка — " + e.getMessage());
        } finally {
            metrics.parsingFinished(timer, result);
            onFinish.run();
        }
    }

    /**
     * Производитель: последовательно скачивает страницы (у ЛитРес курсорная пагинация)
     * и кладёт отзывы в блокирующую очередь. put() ждёт, если воркеры не успевают.
     */
    private int produce(BlockingQueue<SourceReview> rawQueue) throws InterruptedException {
        String cursor = null;
        int pages = 0;
        while (pages < properties.maxPages()) {
            SourceReviewPage page = sourceClient.fetchReviews(artId, cursor, properties.pageSize());
            pages++;
            for (SourceReview review : page.reviews()) {
                rawQueue.put(review);
            }
            if (!page.hasNext()) {
                break;
            }
            cursor = page.nextCursor();
        }
        return pages;
    }

    /** Сохраняет в H2 только отзывы, которых там ещё нет (при повторном парсинге). */
    private List<ReviewDto> saveNew(Queue<ReviewEntity> parsed) {
        Set<String> known = new HashSet<>(reviewRepository.findExternalIdsByArtId(artId));
        List<ReviewEntity> fresh = parsed.stream()
                .filter(review -> known.add(review.getExternalId()))
                .toList();
        return reviewRepository.saveAll(fresh).stream()
                .map(ReviewDto::from)
                .toList();
    }
}
