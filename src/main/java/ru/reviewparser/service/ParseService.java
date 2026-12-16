package ru.reviewparser.service;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;

import org.springframework.stereotype.Service;
import ru.reviewparser.client.ReviewSourceClient;
import ru.reviewparser.config.ParserProperties;
import ru.reviewparser.dto.ParseResponse;
import ru.reviewparser.logging.AsyncFileLogger;
import ru.reviewparser.metrics.ParserMetrics;
import ru.reviewparser.parser.LitresUrlParser;
import ru.reviewparser.repository.ReviewRepository;
import ru.reviewparser.storage.FileReviewStorage;

/**
 * Принимает ссылки на книги и отправляет задачи парсинга в кастомный ExecutorService.
 */
@Service
public class ParseService {

    /** ID книг, которые парсятся прямо сейчас (потокобезопасное множество). */
    private final Set<Long> activeBooks = ConcurrentHashMap.newKeySet();

    private final ExecutorService parserExecutor;
    private final ReviewSourceClient sourceClient;
    private final ReviewRepository reviewRepository;
    private final FileReviewStorage fileStorage;
    private final AsyncFileLogger fileLogger;
    private final ParserProperties properties;
    private final ParserMetrics metrics;

    public ParseService(ExecutorService parserExecutor,
                        ReviewSourceClient sourceClient,
                        ReviewRepository reviewRepository,
                        FileReviewStorage fileStorage,
                        AsyncFileLogger fileLogger,
                        ParserProperties properties,
                        ParserMetrics metrics) {
        this.parserExecutor = parserExecutor;
        this.sourceClient = sourceClient;
        this.reviewRepository = reviewRepository;
        this.fileStorage = fileStorage;
        this.fileLogger = fileLogger;
        this.properties = properties;
        this.metrics = metrics;
    }

    /**
     * Поставить книгу в очередь на парсинг. Одна книга не парсится в двух потоках одновременно.
     */
    public ParseResponse submit(String url) {
        long artId = LitresUrlParser.extractArtId(url);
        // add() атомарен: из двух одновременных запросов задачу создаст только один
        if (!activeBooks.add(artId)) {
            return new ParseResponse(artId, "ALREADY_RUNNING");
        }
        BookParseJob job = new BookParseJob(artId, sourceClient, reviewRepository, fileStorage,
                fileLogger, properties, metrics, () -> activeBooks.remove(artId));
        try {
            parserExecutor.execute(job);
        } catch (RejectedExecutionException e) {
            activeBooks.remove(artId);
            throw new IllegalStateException("Очередь задач переполнена, попробуйте позже");
        }
        return new ParseResponse(artId, "QUEUED");
    }

    public boolean isRunning(long artId) {
        return activeBooks.contains(artId);
    }
}
