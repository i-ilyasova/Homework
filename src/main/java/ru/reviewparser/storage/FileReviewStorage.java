package ru.reviewparser.storage;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.stream.Stream;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import ru.reviewparser.config.ParserProperties;
import ru.reviewparser.dto.ReviewDto;

/**
 * Хранилище отзывов в собственном файле (формат JSON Lines: один отзыв = одна строка).
 * <p>
 * Несколько потоков парсинга пишут в один файл одновременно, поэтому доступ
 * защищён {@link ReentrantReadWriteLock}: запись эксклюзивная, чтение — общее.
 */
@Component
public class FileReviewStorage {

    private final Path file;
    private final ObjectMapper objectMapper;
    private final ReentrantReadWriteLock lock = new ReentrantReadWriteLock();

    @Autowired
    public FileReviewStorage(ParserProperties properties, ObjectMapper objectMapper) {
        this(Path.of(properties.storageFile()), objectMapper);
    }

    public FileReviewStorage(Path file, ObjectMapper objectMapper) {
        this.file = file;
        this.objectMapper = objectMapper;
    }

    public void appendAll(List<ReviewDto> reviews) {
        lock.writeLock().lock();
        try {
            if (file.getParent() != null) {
                Files.createDirectories(file.getParent());
            }
            try (BufferedWriter writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND)) {
                for (ReviewDto review : reviews) {
                    writer.write(objectMapper.writeValueAsString(review));
                    writer.newLine();
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Не удалось записать отзывы в файл " + file, e);
        } finally {
            lock.writeLock().unlock();
        }
    }

    /** Все строки файла. Пока идёт чтение, запись ждёт. */
    public List<String> readAll() {
        lock.readLock().lock();
        try {
            if (!Files.exists(file)) {
                return List.of();
            }
            try (Stream<String> lines = Files.lines(file, StandardCharsets.UTF_8)) {
                return lines.toList();
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Не удалось прочитать файл " + file, e);
        } finally {
            lock.readLock().unlock();
        }
    }
}
