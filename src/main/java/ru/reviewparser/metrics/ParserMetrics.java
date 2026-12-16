package ru.reviewparser.metrics;

import java.util.Locale;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.stereotype.Component;
import ru.reviewparser.repository.ReviewRepository;

/**
 * Метрики парсинга (Micrometer). Prometheus забирает их с {@code /actuator/prometheus}.
 * <ul>
 *   <li>{@code parser.book.duration} — время парсинга одной книги (Timer с гистограммой);</li>
 *   <li>{@code parser.book.parsed} — сколько книг обработано, тег {@code result}: success, error, interrupted;</li>
 *   <li>{@code parser.reviews.saved} — сколько новых отзывов записано в H2;</li>
 *   <li>{@code parser.reviews.stored} — сколько отзывов лежит в H2 прямо сейчас (Gauge).</li>
 * </ul>
 */
@Component
public class ParserMetrics {

    /** Чем закончился парсинг книги — значение тега {@code result}. */
    public enum Result {
        SUCCESS, ERROR, INTERRUPTED;

        String tag() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    private final MeterRegistry registry;
    private final Counter savedReviews;

    public ParserMetrics(MeterRegistry registry, ReviewRepository reviewRepository) {
        this.registry = registry;
        this.savedReviews = Counter.builder("parser.reviews.saved")
                .description("Новые отзывы, записанные в базу")
                .register(registry);
        // счётчики регистрируются сразу, чтобы в Prometheus были нули, а не пустота
        for (Result result : Result.values()) {
            parsedCounter(result);
        }
        Gauge.builder("parser.reviews.stored", reviewRepository, ReviewRepository::count)
                .description("Отзывов в базе сейчас")
                .register(registry);
    }

    /** Засечь начало парсинга. Возвращённый замер передаётся в {@link #parsingFinished}. */
    public Timer.Sample startParsing() {
        return Timer.start(registry);
    }

    /** Остановить замер времени и учесть результат парсинга книги. */
    public void parsingFinished(Timer.Sample sample, Result result) {
        sample.stop(Timer.builder("parser.book.duration")
                .description("Время парсинга одной книги")
                .tag("result", result.tag())
                .register(registry));
        parsedCounter(result).increment();
    }

    public void reviewsSaved(int count) {
        savedReviews.increment(count);
    }

    private Counter parsedCounter(Result result) {
        return Counter.builder("parser.book.parsed")
                .description("Обработанные книги по результату")
                .tag("result", result.tag())
                .register(registry);
    }
}
