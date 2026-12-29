# Review Parser

Многопоточный парсер отзывов о книгах с сайта ЛитРес (вариант 5). Сервис собирает текст отзыва, оценку, имя автора и дату, сохраняет их в H2 и в собственный файл и отдаёт через эндпоинт `/answer` с фильтрацией, сортировкой и пагинацией. Рядом работает второй сервис, `review-stats`: он считает статистику оценок по книге.

## Требования

JDK 17 или новее. Maven устанавливать не нужно: в проекте есть Maven Wrapper.
Для мониторинга нужен Docker (Docker Desktop или аналог) с `docker compose`.

## Установка и запуск

1. Клонируйте репозиторий:
```bash
git clone https://github.com/i-ilyasova/Homework.git
cd Homework
```

2. Запустите проект:
```bash
# macOS / Linux
./mvnw spring-boot:run

# Windows
mvnw.cmd spring-boot:run
```

Или откройте проект в IntelliJ IDEA и запустите класс `ru.reviewparser.ReviewParserApplication`.

Через 3 секунды после запуска планировщик сам собирает отзывы трёх книг из `application.yml` («Гиперион», «1984», «Шантарам»). Примерно через 15 секунд данные уже доступны.

После запуска:
- Результаты: http://localhost:8080/answer
- H2-консоль: http://localhost:8080/h2-console (JDBC URL `jdbc:h2:mem:reviews`, пользователь `sa`, пароль пустой)
- Отзывы в файле: `data/reviews.jsonl`
- Лог потока-демона: `logs/parser.log`

3. Сервис статистики (по желанию, в отдельном терминале):
```bash
./mvnw -f review-stats/pom.xml spring-boot:run
```

4. Запуск тестов:
```bash
./mvnw test
./mvnw -f review-stats/pom.xml test
```

## API Эндпоинты

Базовый URL: `http://localhost:8080`

### Парсинг
- `POST /api/parse` — Поставить книгу в очередь на парсинг. Принимает ссылку на книгу ЛитРес или её ID.

  Пример запроса:
  ```bash
  curl -X POST http://localhost:8080/api/parse \
    -H "Content-Type: application/json" \
    -d '{"url": "https://www.litres.ru/book/gregori-devid-roberts/ten-gory-17042658/"}'
  ```
  Тело запроса:
  ```json
  {"url": "https://www.litres.ru/book/gregori-devid-roberts/ten-gory-17042658/"}
  ```
  Ответ `202 Accepted`:
  ```json
  {"artId": 17042658, "status": "QUEUED"}
  ```
  Если эта книга уже парсится, вернётся `"status": "ALREADY_RUNNING"`.

### Результаты
- `GET /answer` — Список отзывов из H2. Фильтрация, сортировка и пагинация выполняются в SQL.
  - `artId` — ID книги;
  - `minRating`, `maxRating` — диапазон оценки от 1 до 5;
  - `author` — часть имени автора отзыва;
  - `sortBy` — `date`, `rating` или `author` (по умолчанию `date`);
  - `order` — `asc` или `desc` (по умолчанию `desc`);
  - `page`, `size` — номер страницы с 0 и её размер от 1 до 100 (по умолчанию `0` и `10`).

  Пример: http://localhost:8080/answer?artId=125226&minRating=4&sortBy=rating&order=desc&page=0&size=5

  Ответ:
  ```json
  {
    "items": [
      {
        "id": 17,
        "artId": 125226,
        "author": "Анна",
        "rating": 5,
        "text": "Текст отзыва...",
        "publishedAt": "2024-03-15T12:40:11"
      }
    ],
    "page": 0,
    "size": 5,
    "totalElements": 212,
    "totalPages": 43
  }
  ```
  При неверных параметрах возвращается `400` с описанием ошибки: `{"status": 400, "error": "..."}`.

### Статистика
- `GET /api/books/{artId}/ratings` — сколько отзывов книги с каждой оценкой (используется сервисом `review-stats`).
- `GET http://localhost:8081/stats/{artId}` — средняя оценка и доля положительных отзывов (сервис `review-stats`):
  ```json
  {"artId": 129098, "reviews": 299, "rated": 256, "averageRating": 4.57421875, "positiveShare": 0.890625}
  ```

### Служебные
- `GET /h2-console` — Веб-консоль базы данных H2.
- `GET /actuator/health` — состояние приложения и базы.
- `GET /actuator/info` — название приложения и версия Java.
- `GET /actuator/metrics` — список метрик; конкретная метрика: `/actuator/metrics/http.server.requests`.
- `GET /actuator/threaddump` — дамп потоков JVM.
- `GET /actuator/prometheus` — все метрики в формате Prometheus.

## Мониторинг

Метрики собираются через **Micrometer** и отдаются на `/actuator/prometheus`, а **Prometheus** забирает их каждые 5 секунд.

1. Запустите приложение: `./mvnw spring-boot:run`.
2. Запустите Prometheus:
```bash
docker compose up -d
```
3. Откройте http://localhost:9090 — цель `review-parser` должна быть в состоянии `UP` (Status → Targets).
4. Откройте Grafana: http://localhost:3000 — дашборд **Review Parser** с метриками парсинга, HTTP и JVM (для правки войти `admin` / `admin`).

Метрики парсинга:

| Метрика в Prometheus | Тип | Что показывает |
|---|---|---|
| `parser_book_duration_seconds` | Timer (гистограмма) | время парсинга одной книги, тег `result` |
| `parser_book_parsed_total` | Counter | число парсингов книг, тег `result`: `success`, `error`, `interrupted` |
| `parser_reviews_saved_total` | Counter | сколько новых отзывов записано в базу |
| `parser_reviews_stored` | Gauge | сколько отзывов лежит в базе сейчас |

Примеры запросов:
- среднее время парсинга книги: `parser_book_duration_seconds_sum / parser_book_duration_seconds_count`
- p95 времени парсинга: `histogram_quantile(0.95, sum by (le) (rate(parser_book_duration_seconds_bucket[5m])))`
- ошибочные парсинги за 5 минут: `increase(parser_book_parsed_total{result="error"}[5m])`

Остановить Prometheus, Grafana и Jaeger: `docker compose down` (с флагом `-v` удалятся и накопленные данные).

## Трейсинг

Каждый HTTP-запрос, этап парсинга и SQL-запрос записывается через **OpenTelemetry** и отправляется в **Jaeger** (запускается той же командой `docker compose up -d`).

1. Запустите парсинг книги или запросите статистику.
2. Откройте http://localhost:16686, выберите сервис `review-parser` или `review-stats` и нажмите Find Traces.

Время этапов есть и в `logs/parser.log` вместе с traceId — его можно вставить в поиск Jaeger.

## Нагрузочное тестирование и профилирование

Для замеров есть профиль `perf`: планировщик выключен, а база заполняется 20 000 сгенерированными отзывами, поэтому результаты повторяемы и ЛитРес не получает лишних запросов.
```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=perf
```

- `perf/run-jmeter.sh before 20 60` — нагрузочный тест `/answer` в JMeter (метка, пользователей, секунд) с HTML-отчётом;
- `perf/diagnostics.sh before 40` — thread dump, гистограмма классов, heap dump и запись JFR;
- `./mvnw test-compile exec:exec` — JMH-бенчмарки (for / Stream / parallelStream, структуры данных).

Подробная инструкция, включая VisualVM: [docs/profiling.md](docs/profiling.md). Результаты замеров: [docs/performance-report.md](docs/performance-report.md). Деление на сервисы: [docs/architecture.md](docs/architecture.md). Презентация: [docs/presentation.pptx](docs/presentation.pptx).

## Разработка

Проект использует:
- **Java 17** и **Spring Boot 3.5** — веб-фреймворк (Spring MVC).
- **Spring Data JPA** и **H2** — ORM и встроенная база данных.
- **RestTemplate** — HTTP-запросы к API ЛитРес.
- **java.util.concurrent** — пул потоков `ThreadPoolExecutor`, планировщик `ScheduledExecutorService`, блокирующие очереди, `Semaphore`, `CountDownLatch`, `ReentrantReadWriteLock`.
- **Jsoup** — очистка HTML в тексте отзывов.
- **Spring Boot Actuator** и **Micrometer** — метрики приложения.
- **Prometheus** и **Grafana** (в Docker) — сбор, хранение и графики метрик.
- **OpenTelemetry** и **Jaeger** (в Docker) — трейсинг.
- **JMeter**, **JMH**, **VisualVM**, **JFR** — нагрузочное тестирование, бенчмарки и профилирование.
- **JUnit 5** и **MockMvc** — тесты.

## Цель проекта

Код написан в образовательных целях (домашнее задание по многопоточности, вариант 5, и задание по управлению производительностью).
