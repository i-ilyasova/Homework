package ru.reviewparser.config;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Настройки парсера из блока {@code parser} в application.yml.
 */
@ConfigurationProperties(prefix = "parser")
public record ParserProperties(
        @DefaultValue("https://api.litres.ru/foundation") String sourceBaseUrl,
        @DefaultValue("50") int pageSize,
        @DefaultValue("6") int maxPages,
        @DefaultValue("3") int threads,
        @DefaultValue("3") int workersPerBook,
        @DefaultValue("2") int maxConcurrentRequests,
        @DefaultValue("150") long requestDelayMs,
        @DefaultValue("4") int filterParallelism,
        @DefaultValue("data/reviews.jsonl") String storageFile,
        @DefaultValue("logs/parser.log") String logFile,
        @DefaultValue("true") boolean schedulerEnabled,
        @DefaultValue("600") long schedulerPeriodSeconds,
        List<String> seedUrls) {

    public ParserProperties {
        seedUrls = seedUrls == null ? List.of() : List.copyOf(seedUrls);
    }
}
