package ru.reviewparser.config;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Все пулы потоков приложения.
 */
@Configuration
public class ConcurrencyConfig {

    /**
     * Кастомный ExecutorService для задач парсинга: одна задача = одна книга.
     * Задачи ждут свободный поток в блокирующей очереди ArrayBlockingQueue.
     */
    @Bean(destroyMethod = "shutdownNow")
    public ExecutorService parserExecutor(ParserProperties properties) {
        return new ThreadPoolExecutor(
                properties.threads(),
                properties.threads(),
                0L, TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(50),
                new NamedThreadFactory("parser", false));
    }

    /**
     * Планировщик (ScheduledExecutorService) для периодического обновления отзывов.
     */
    @Bean(destroyMethod = "shutdownNow")
    public ScheduledExecutorService scheduledExecutor() {
        return new ScheduledThreadPoolExecutor(1, new NamedThreadFactory("scheduler", true));
    }

    /**
     * Отдельный ForkJoinPool для parallelStream при фильтрации,
     * чтобы не занимать общий ForkJoinPool.commonPool().
     */
    @Bean(destroyMethod = "shutdownNow")
    public ForkJoinPool filterPool(ParserProperties properties) {
        return new ForkJoinPool(properties.filterParallelism());
    }
}
