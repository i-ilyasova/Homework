package ru.reviewparser.demo;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import ru.reviewparser.config.ParserProperties;
import ru.reviewparser.entity.ReviewEntity;
import ru.reviewparser.logging.AsyncFileLogger;
import ru.reviewparser.repository.ReviewRepository;

/**
 * Заполняет H2 сгенерированными отзывами для нагрузочного тестирования.
 * <p>
 * Работает только при {@code parser.demo-reviews > 0} (профиль {@code perf}).
 * Так замеры повторяемы и не зависят от ЛитРес: сайт не получает лишних запросов,
 * а объём данных одинаковый до и после оптимизаций.
 */
@Component
public class DemoDataLoader {

    /** ID книг начинаются с 1001, чтобы не пересекаться с настоящими. */
    public static final long FIRST_BOOK_ID = 1001;
    public static final int BOOKS = 20;

    private static final int CHUNK = 1000;
    private static final String[] AUTHORS = {
            "Анна", "Борис", "Виктория", "Глеб", "Дарья", "Евгений", "Жанна", "Захар",
            "Ирина", "Кирилл", "Лена", "Максим", "Нина", "Олег", "Полина", "Роман"};
    private static final String[] WORDS = {
            "книга", "сюжет", "герой", "автор", "читать", "очень", "интересно", "финал",
            "персонаж", "история", "стиль", "мир", "глава", "понравилось", "советую",
            "медленно", "неожиданно", "перевод", "атмосфера", "язык", "смысл", "конец"};

    private final ReviewRepository reviewRepository;
    private final ParserProperties properties;
    private final AsyncFileLogger fileLogger;

    public DemoDataLoader(ReviewRepository reviewRepository,
                          ParserProperties properties,
                          AsyncFileLogger fileLogger) {
        this.reviewRepository = reviewRepository;
        this.properties = properties;
        this.fileLogger = fileLogger;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void load() {
        int total = properties.demoReviews();
        if (total <= 0 || reviewRepository.count() > 0) {
            return;
        }
        long start = System.currentTimeMillis();
        // фиксированный seed: при каждом запуске одни и те же данные
        Random random = new Random(42);
        List<ReviewEntity> chunk = new ArrayList<>(CHUNK);
        for (int i = 0; i < total; i++) {
            chunk.add(generate(i, random));
            if (chunk.size() == CHUNK) {
                reviewRepository.saveAll(chunk);
                chunk.clear();
            }
        }
        reviewRepository.saveAll(chunk);
        fileLogger.info("Демо-данные: сгенерировано отзывов " + total
                + " за " + (System.currentTimeMillis() - start) + " мс");
    }

    private static ReviewEntity generate(int index, Random random) {
        long artId = FIRST_BOOK_ID + index % BOOKS;
        String author = AUTHORS[random.nextInt(AUTHORS.length)] + " " + (index % 97);
        Integer rating = random.nextInt(10) == 0 ? null : random.nextInt(5) + 1;
        LocalDateTime publishedAt = LocalDateTime.of(2015, 1, 1, 0, 0)
                .plusMinutes(random.nextInt(10 * 365 * 24 * 60));
        return new ReviewEntity("demo-" + index, artId, author, rating, text(random), publishedAt);
    }

    /** Текст из 1–4 абзацев по 10–40 слов: по размеру похоже на настоящие отзывы. */
    private static String text(Random random) {
        StringBuilder text = new StringBuilder();
        int paragraphs = random.nextInt(4) + 1;
        for (int p = 0; p < paragraphs; p++) {
            if (p > 0) {
                text.append("\n\n");
            }
            int words = random.nextInt(31) + 10;
            for (int w = 0; w < words; w++) {
                if (w > 0) {
                    text.append(' ');
                }
                text.append(WORDS[random.nextInt(WORDS.length)]);
            }
            text.append('.');
        }
        return text.toString();
    }
}
