package ru.reviewparser.metrics;

import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;
import org.springframework.stereotype.Component;
import ru.reviewparser.logging.AsyncFileLogger;

/**
 * Замер времени каждого этапа парсинга.
 * <p>
 * Один {@link Observation} даёт сразу две вещи: span в трейсе (OpenTelemetry → Jaeger)
 * и метрику {@code parser.stage} для Prometheus. Длительность также пишется в лог.
 */
@Component
public class ParserStages {

    /** Этапы парсинга книги: BOOK — весь парсинг, остальные вложены в него. */
    public enum Stage {
        BOOK, FETCH, PARSE, SAVE_DB, SAVE_FILE;

        String tag() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    private final ObservationRegistry registry;
    private final AsyncFileLogger fileLogger;

    public ParserStages(ObservationRegistry registry, AsyncFileLogger fileLogger) {
        this.registry = registry;
        this.fileLogger = fileLogger;
    }

    /** Выполнить этап и вернуть его результат. Ошибка этапа попадает в span и летит дальше. */
    public <T> T measure(Stage stage, long artId, Supplier<T> action) {
        return Observation.createNotStarted("parser.stage", registry)
                .contextualName("parser " + stage.tag())
                .lowCardinalityKeyValue("stage", stage.tag())
                // ID книги — только в span: в метрике он создал бы отдельный ряд на каждую книгу
                .highCardinalityKeyValue("artId", String.valueOf(artId))
                .observe(() -> {
                    long start = System.nanoTime();
                    try {
                        return action.get();
                    } finally {
                        fileLogger.info("Книга " + artId + ": этап " + stage.tag() + " — "
                                + TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start) + " мс");
                    }
                });
    }

    public void measure(Stage stage, long artId, Runnable action) {
        measure(stage, artId, () -> {
            action.run();
            return null;
        });
    }
}
