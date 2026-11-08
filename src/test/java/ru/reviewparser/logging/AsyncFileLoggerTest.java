package ru.reviewparser.logging;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AsyncFileLoggerTest {

    @TempDir
    Path tempDir;

    @Test
    void daemonThreadWritesMessagesFromSeveralThreads() throws Exception {
        Path file = tempDir.resolve("logs/test.log");
        AsyncFileLogger logger = new AsyncFileLogger(file);
        logger.start();
        assertThat(logger.isDaemonAlive()).isTrue();

        Thread[] threads = new Thread[4];
        for (int t = 0; t < threads.length; t++) {
            int threadNo = t;
            threads[t] = new Thread(() -> {
                for (int i = 0; i < 25; i++) {
                    logger.info("поток " + threadNo + " сообщение " + i);
                }
            }, "writer-" + t);
            threads[t].start();
        }
        for (Thread thread : threads) {
            thread.join();
        }
        logger.stop(); // дописывает очередь и останавливает демон

        List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        assertThat(lines).hasSize(1 + 100); // строка о запуске + 100 сообщений
        assertThat(lines).anyMatch(line -> line.contains("[writer-2] INFO поток 2 сообщение 24"));
        assertThat(logger.isDaemonAlive()).isFalse();
    }
}
