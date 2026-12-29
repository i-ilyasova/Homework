package ru.reviewparser.logging;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import ru.reviewparser.config.ParserProperties;

/**
 * Асинхронный логгер в собственный файл.
 * <p>
 * Любой поток кладёт строку в {@link BlockingQueue} и сразу продолжает работу,
 * а отдельный <b>поток-демон</b> забирает строки из очереди и пишет их в файл.
 */
@Component
public class AsyncFileLogger {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final String STOP = "__STOP__";

    private final Path logFile;
    private final BlockingQueue<String> queue = new LinkedBlockingQueue<>();
    private Thread writerThread;

    @Autowired
    public AsyncFileLogger(ParserProperties properties) {
        this(Path.of(properties.logFile()));
    }

    public AsyncFileLogger(Path logFile) {
        this.logFile = logFile;
    }

    @PostConstruct
    public void start() {
        writerThread = new Thread(this::writeLoop, "file-logger-daemon");
        writerThread.setDaemon(true);
        writerThread.start();
        info("Логгер запущен, файл: " + logFile.toAbsolutePath());
    }

    public void info(String message) {
        write("INFO", message);
    }

    public void error(String message) {
        write("ERROR", message);
    }

    private void write(String level, String message) {
        // traceId кладёт в MDC OpenTelemetry — по нему трейс находится в Jaeger
        String traceId = MDC.get("traceId");
        queue.add(TIME.format(LocalDateTime.now())
                + " [" + Thread.currentThread().getName() + "] "
                + (traceId == null ? "" : "[" + traceId + "] ")
                + level + " " + message);
    }

    /** Работа потока-демона: забрать строку из очереди и дописать её в файл. */
    private void writeLoop() {
        try {
            if (logFile.getParent() != null) {
                Files.createDirectories(logFile.getParent());
            }
            try (BufferedWriter writer = Files.newBufferedWriter(logFile, StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND)) {
                while (true) {
                    String line = queue.take();
                    if (STOP.equals(line)) {
                        return;
                    }
                    writer.write(line);
                    writer.newLine();
                    if (queue.isEmpty()) {
                        writer.flush();
                    }
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (IOException e) {
            System.err.println("Не удалось писать в файл логов " + logFile + ": " + e.getMessage());
        }
    }

    /** Дописать всё, что осталось в очереди, и остановить поток. */
    @PreDestroy
    public void stop() throws InterruptedException {
        queue.add(STOP);
        writerThread.join(3000);
    }

    public boolean isDaemonAlive() {
        return writerThread != null && writerThread.isAlive() && writerThread.isDaemon();
    }
}
