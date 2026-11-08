package ru.reviewparser.scheduler;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import ru.reviewparser.config.ParserProperties;
import ru.reviewparser.logging.AsyncFileLogger;
import ru.reviewparser.repository.ReviewRepository;
import ru.reviewparser.service.ParseService;

/**
 * Планировщик на {@link ScheduledExecutorService}.
 * <p>
 * Через 3 секунды после старта собирает книги из {@code seed-urls},
 * а затем каждые {@code scheduler-period-seconds} обновляет отзывы по всем сохранённым книгам.
 * Сам планировщик только раздаёт задачи — парсинг идёт в пуле {@code parserExecutor}.
 */
@Component
public class ParserScheduler {

    private static final long INITIAL_DELAY_SECONDS = 3;

    private final ScheduledExecutorService scheduler;
    private final ParseService parseService;
    private final ReviewRepository reviewRepository;
    private final ParserProperties properties;
    private final AsyncFileLogger fileLogger;

    public ParserScheduler(ScheduledExecutorService scheduledExecutor,
                           ParseService parseService,
                           ReviewRepository reviewRepository,
                           ParserProperties properties,
                           AsyncFileLogger fileLogger) {
        this.scheduler = scheduledExecutor;
        this.parseService = parseService;
        this.reviewRepository = reviewRepository;
        this.properties = properties;
        this.fileLogger = fileLogger;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void start() {
        if (!properties.schedulerEnabled()) {
            fileLogger.info("Планировщик отключён настройкой parser.scheduler-enabled=false");
            return;
        }
        scheduler.scheduleWithFixedDelay(this::runOnce,
                INITIAL_DELAY_SECONDS, properties.schedulerPeriodSeconds(), TimeUnit.SECONDS);
        fileLogger.info("Планировщик запущен: каждые " + properties.schedulerPeriodSeconds() + " с");
    }

    /** Один проход: поставить в очередь стартовые книги и все книги, которые уже есть в H2. */
    void runOnce() {
        // исключение отменило бы все следующие запуски scheduleWithFixedDelay, поэтому ловим всё
        try {
            Set<String> urls = new LinkedHashSet<>(properties.seedUrls());
            reviewRepository.findAllArtIds().forEach(id -> urls.add(String.valueOf(id)));
            for (String url : urls) {
                parseService.submit(url);
            }
            fileLogger.info("Планировщик: поставлено книг в очередь — " + urls.size());
        } catch (RuntimeException e) {
            fileLogger.error("Планировщик: ошибка — " + e.getMessage());
        }
    }
}
