package ru.reviewparser.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.openjdk.jmh.results.format.ResultFormatType;
import org.openjdk.jmh.runner.Runner;
import org.openjdk.jmh.runner.RunnerException;
import org.openjdk.jmh.runner.options.Options;
import org.openjdk.jmh.runner.options.OptionsBuilder;

/**
 * Запуск всех JMH-бенчмарков: {@code ./mvnw test-compile exec:exec}.
 * Результаты — в консоли и в perf/results/jmh/results.json (можно открыть на jmh.morethan.io).
 * Аргумент — часть имени бенчмарка, чтобы запустить не все: {@code -Dexec.args="... Parsing"}.
 */
public final class BenchmarkRunner {

    private BenchmarkRunner() {
    }

    public static void main(String[] args) throws IOException, RunnerException {
        String filter = args.length > 0 ? args[0] : "";
        Path results = Path.of("perf/results/jmh/results" + (filter.isEmpty() ? "" : "-" + filter) + ".json");
        Files.createDirectories(results.getParent());
        Options options = new OptionsBuilder()
                .include("ru.reviewparser.service.*" + filter + ".*Benchmark")
                // профайлер gc показывает, сколько памяти выделяется за одну операцию
                .addProfiler("gc")
                .resultFormat(ResultFormatType.JSON)
                .result(results.toString())
                .build();
        new Runner(options).run();
    }
}
