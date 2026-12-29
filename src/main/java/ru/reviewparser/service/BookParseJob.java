package ru.reviewparser.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import io.micrometer.context.ContextSnapshotFactory;
import io.micrometer.core.instrument.Timer;
import ru.reviewparser.client.ReviewSourceClient;
import ru.reviewparser.client.SourceReview;
import ru.reviewparser.client.SourceReviewPage;
import ru.reviewparser.config.ParserProperties;
import ru.reviewparser.dto.ReviewDto;
import ru.reviewparser.entity.ReviewEntity;
import ru.reviewparser.logging.AsyncFileLogger;
import ru.reviewparser.metrics.ParserMetrics;
import ru.reviewparser.metrics.ParserStages;
import ru.reviewparser.metrics.ParserStages.Stage;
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
 * Время парсинга и его результат (успех / ошибка / прерывание) уходят в {@link ParserMetrics},
 * время каждого этапа — в {@link ParserStages}.
 */
public class BookParseJob implements Runnable {

    private final long artId;
    private final ReviewSourceClient sourceClient;
    private final ReviewSaveService saveService;
    private final FileReviewStorage fileStorage;
    private final AsyncFileLogger fileLogger;
    private final ParserProperties properties;
    private final ParserMetrics metrics;
    private final ParserStages stages;
    private final Runnable onFinish;

    public BookParseJob(long artId,
                        ReviewSourceClient sourceClient,
                        ReviewSaveService saveService,
                        FileReviewStorage fileStorage,
                        AsyncFileLogger fileLogger,
                        ParserProperties properties,
                        ParserMetrics metrics,
                        ParserStages stages,
                        Runnable onFinish) {
        this.artId = artId;
        this.sourceClient = sourceClient;
        this.saveService = saveService;
        this.fileStorage = fileStorage;
        this.fileLogger = fileLogger;
        this.properties = properties;
        this.metrics = metrics;
        this.stages = stages;
        this.onFinish = onFinish;
    }

    @Override
    public void run() {
        stages.measure(Stage.BOOK, artId, this::parseBook);
    }

    private void parseBook() {
        fileLogger.info("Старт парсинга книги " + artId);
        Timer.Sample timer = metrics.startParsing();
        ParserMetrics.Result result = ParserMetrics.Result.ERROR;
        int workersCount = properties.workersPerBook();
        BlockingQueue<SourceReview> rawQueue = new LinkedBlockingQueue<>(properties.pageSize() * 2);
        Queue<ReviewEntity> parsed = new ConcurrentLinkedQueue<>();
        CountDownLatch workersDone = new CountDownLatch(workersCount);
        List<Thread> workers = new ArrayList<>();
        List<ReviewWorker> reviewWorkers = new ArrayList<>();

        try {
            for (int i = 1; i <= workersCount; i++) {
                ReviewWorker reviewWorker = new ReviewWorker(artId, rawQueue, parsed, workersDone);
                reviewWorkers.add(reviewWorker);
                Runnable task = () -> stages.measure(Stage.PARSE, artId, reviewWorker);
                // контекст трейса хранится в ThreadLocal, новому потоку его нужно передать явно
                Thread worker = new Thread(
                        ContextSnapshotFactory.builder().build().captureAll().wrap(task),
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

            // этап parse включает ожидание страниц, поэтому чистое время разбора считаем отдельно
            long parseNanos = reviewWorkers.stream().mapToLong(ReviewWorker::busyNanos).sum();
            List<ReviewDto> saved = stages.measure(Stage.SAVE_DB, artId, () -> saveService.saveNew(artId, parsed));
            metrics.reviewsSaved(saved.size());
            stages.measure(Stage.SAVE_FILE, artId, () -> fileStorage.appendAll(saved));
            fileLogger.info("Книга " + artId + ": страниц " + pages + ", разобрано " + parsed.size()
                    + ", новых сохранено " + saved.size()
                    + ", чистое время разбора " + TimeUnit.NANOSECONDS.toMillis(parseNanos) + " мс");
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
            String after = cursor;
            SourceReviewPage page = stages.measure(Stage.FETCH, artId,
                    () -> sourceClient.fetchReviews(artId, after, properties.pageSize()));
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
}
