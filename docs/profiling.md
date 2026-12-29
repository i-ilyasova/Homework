# Профилирование и нагрузочное тестирование

Инструкция: как поднять окружение, нагрузить приложение и снять данные для анализа.

## Подготовка

Нужны JDK 17+, Docker, JMeter и VisualVM:
```bash
brew install jmeter
brew install --cask visualvm
```

1. Запустите Prometheus, Grafana и Jaeger:
```bash
docker compose up -d
```
2. Запустите приложение в профиле `perf`:
```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=perf
```
В этом профиле планировщик отключён, а база заполняется 20 000 сгенерированными отзывами (`DemoDataLoader`), поэтому замеры повторяемы и не нагружают ЛитРес.

## Настройка JVM

Флаги заданы в `pom.xml` (плагин `spring-boot-maven-plugin`):

| Флаг | Зачем |
|---|---|
| `-Xms1g -Xmx1g` | фиксированный размер кучи: замеры до и после оптимизаций сравнимы |
| `-XX:+UseG1GC` | сборщик G1 (по умолчанию в JDK 17+, указан явно) |
| `-Xlog:gc*:file=logs/gc.log` | лог сборок мусора с временем, причиной и длительностью пауз |
| `-XX:+HeapDumpOnOutOfMemoryError` | дамп кучи в `logs/` при нехватке памяти |
| `optimizedLaunch=false` | без `-XX:TieredStopAtLevel=1`, иначе JIT не оптимизирует код и замеры нечестные |

## Micrometer и Prometheus

- Зависимости в `pom.xml`: `spring-boot-starter-actuator` и `micrometer-registry-prometheus`.
- В `application.yml` открыт эндпоинт `/actuator/prometheus` и включены гистограммы для `parser.book.duration` и `http.server.requests` — по ним считаются p95 и p99.
- Свои метрики создаёт `ParserMetrics`: время парсинга, успешные и ошибочные книги, записанные отзывы. Время этапов — `ParserStages`.
- Prometheus настроен в `monitoring/prometheus/prometheus.yml`: опрашивает приложение каждые 5 секунд по адресу `host.docker.internal:8080`.
- Проверка: http://localhost:9090 → Status → Targets, цель `review-parser` в состоянии `UP`.

## Grafana

http://localhost:3000 — дашборд **Review Parser** открывается сразу (для правки войти `admin` / `admin`).

Разделы дашборда:
- **Парсинг** — успешные и ошибочные парсинги, время парсинга книги, записи в базу;
- **HTTP** — throughput, latency `/answer` (p50/p95/p99), ответы по статусам;
- **JVM** — heap и области G1, скорость аллокаций, частота и паузы GC, CPU, потоки, соединения HikariCP.

## JMeter

План теста: `perf/jmeter/answer-load.jmx`. N пользователей в течение заданного времени шлют `GET /answer` с разными параметрами из `perf/jmeter/answer-queries.csv`, пауза между запросами 0–200 мс.

Запуск без GUI с HTML-отчётом (метка, пользователей, секунд):
```bash
perf/run-jmeter.sh before 20 60
```
Отчёт: `perf/results/jmeter/before-20users/report/index.html`.

Чтобы получить таблицу для отчёта, откройте план в GUI:
```bash
jmeter -t perf/jmeter/answer-load.jmx
```
Запустите тест зелёной кнопкой ▶ и откройте элементы **Summary Report** и **Aggregate Report** в дереве слева.

## Thread dump и heap dump

Скрипт снимает всё сразу: флаги JVM, три thread dump с интервалом 2 с, гистограмму классов, heap dump и (по желанию) запись JFR.
```bash
perf/diagnostics.sh before-20users 40
```
Результаты: `perf/results/diagnostics/before-20users/`.

Дамп потоков можно снять и через Actuator: `GET /actuator/threaddump` — в JSON (или текстом с заголовком `Accept: text/plain`). Разбор такого дампа — в `docs/performance-report.md`, раздел «Анализ через Actuator».

Как читать thread dump: смотрим, в каком состоянии потоки `http-nio-8080-exec-*` и на каком методе стоят. Если в нескольких снимках подряд много потоков ждут в одном месте (`WAITING` / `TIMED_WAITING` на одном и том же методе), это узкое место.

## VisualVM

1. Запустите VisualVM (из Программ) при работающем приложении.
2. Слева в разделе **Local** дважды кликните `ru.reviewparser.ReviewParserApplication`.
3. Вкладка **Monitor** — CPU, heap, классы и потоки в реальном времени. Здесь же кнопки **Perform GC** и **Heap Dump**.
4. Вкладка **Threads** — состояния потоков; кнопка **Thread Dump** снимает дамп прямо в VisualVM.
5. Вкладка **Sampler** → **CPU** — запустите во время нагрузки JMeter и через 30–60 с остановите: таблица покажет методы, на которые уходит больше всего времени. **Memory** — какие объекты создаются чаще всего.
6. Heap dump открывается через **File → Load** (файл `heap.hprof` из `perf/results/diagnostics/...`). Вкладка **Objects**, сортировка по **Retained** — какие объекты держат больше всего памяти.

Для отчёта сделайте скриншоты Monitor во время нагрузки, Sampler → CPU, Threads и Objects в heap dump.

## JMH

Бенчмарки лежат рядом с тестами: `ReviewParsingBenchmark` (разбор отзывов), `ReviewFilterBenchmark` (фильтрация в памяти, как было до переноса в SQL) и `CollectionBenchmark` (структуры данных).
```bash
./mvnw test-compile exec:exec
```
Результаты печатаются в консоль и сохраняются в `perf/results/jmh/results.json` (можно открыть на https://jmh.morethan.io).
