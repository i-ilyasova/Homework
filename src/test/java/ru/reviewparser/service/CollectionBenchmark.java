package ru.reviewparser.service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Threads;
import org.openjdk.jmh.annotations.Warmup;

/**
 * Обоснование выбора структур данных в проекте.
 * <ul>
 *   <li>множество активных книг в ParseService: ConcurrentHashMap или synchronizedMap (4 потока);</li>
 *   <li>проверка «отзыв уже есть» в ReviewSaveService: список O(n), дерево O(log n), хеш-таблица O(1).</li>
 * </ul>
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 3, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(value = 1, jvmArgs = {"-Xms1g", "-Xmx1g"})
public class CollectionBenchmark {

    @State(Scope.Benchmark)
    public static class ActiveBooks {

        private final Map<Long, Boolean> concurrent = new ConcurrentHashMap<>();
        private final Map<Long, Boolean> locked = Collections.synchronizedMap(new HashMap<>());
    }

    @State(Scope.Benchmark)
    public static class KnownIds {

        @Param({"300", "10000"})
        private int size;

        private List<String> list;
        private Set<String> tree;
        private Set<String> hash;

        @Setup
        public void setUp() {
            list = new ArrayList<>(size);
            for (int i = 0; i < size; i++) {
                list.add(String.valueOf(1_000_000 + i));
            }
            tree = new TreeSet<>(list);
            hash = new HashSet<>(list);
        }

        private String randomId() {
            return String.valueOf(1_000_000 + ThreadLocalRandom.current().nextInt(size));
        }
    }

    @Benchmark
    @Threads(4)
    public Boolean concurrentHashMap(ActiveBooks books) {
        Long artId = ThreadLocalRandom.current().nextLong(1000);
        books.concurrent.putIfAbsent(artId, true);
        return books.concurrent.remove(artId);
    }

    @Benchmark
    @Threads(4)
    public Boolean synchronizedMap(ActiveBooks books) {
        Long artId = ThreadLocalRandom.current().nextLong(1000);
        books.locked.putIfAbsent(artId, true);
        return books.locked.remove(artId);
    }

    @Benchmark
    public boolean listContains(KnownIds ids) {
        return ids.list.contains(ids.randomId());
    }

    @Benchmark
    public boolean treeSetContains(KnownIds ids) {
        return ids.tree.contains(ids.randomId());
    }

    @Benchmark
    public boolean hashSetContains(KnownIds ids) {
        return ids.hash.contains(ids.randomId());
    }
}
