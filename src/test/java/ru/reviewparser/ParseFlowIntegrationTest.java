package ru.reviewparser;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;

import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import ru.reviewparser.client.ReviewSourceClient;
import ru.reviewparser.client.SourceReview;
import ru.reviewparser.client.SourceReviewPage;
import ru.reviewparser.repository.ReviewRepository;
import ru.reviewparser.service.ParseService;

/**
 * Полный сценарий на H2: задача → пул потоков → воркеры → H2 + файл → /answer.
 * Вместо ЛитРес подставлен заглушечный источник, чтобы тест не зависел от сети.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ParseFlowIntegrationTest {

    private static final long BOOK_ID = 777;
    private static final int TOTAL_REVIEWS = 23; // при page-size=5 это 5 страниц
    private static final long BROKEN_BOOK_ID = 666; // заглушка падает на этой книге

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ParseService parseService;
    @Autowired
    private ReviewRepository reviewRepository;
    @Autowired
    private StubSource stubSource;
    @Autowired
    private MeterRegistry meterRegistry;

    @Test
    void parsesBookSavesToH2AndServesAnswer() throws Exception {
        double successBefore = parsedCount("success");
        double savedBefore = savedCount();

        mockMvc.perform(post("/api/parse")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\": \"https://www.litres.ru/book/test/kniga-" + BOOK_ID + "/\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.artId", is((int) BOOK_ID)))
                .andExpect(jsonPath("$.status", is("QUEUED")));

        awaitFinished(BOOK_ID);
        assertThat(reviewRepository.findExternalIdsByArtId(BOOK_ID)).hasSize(TOTAL_REVIEWS);

        mockMvc.perform(get("/answer")
                        .param("artId", String.valueOf(BOOK_ID))
                        .param("minRating", "5")
                        .param("sortBy", "date").param("order", "asc")
                        .param("page", "0").param("size", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(3)))
                .andExpect(jsonPath("$.items[0].rating", is(5)))
                .andExpect(jsonPath("$.items[0].text", is("Отзыв номер 4")))
                .andExpect(jsonPath("$.totalElements", is(4)));

        // повторный парсинг не создаёт дублей
        parseService.submit(String.valueOf(BOOK_ID));
        awaitFinished(BOOK_ID);
        assertThat(reviewRepository.findExternalIdsByArtId(BOOK_ID)).hasSize(TOTAL_REVIEWS);

        // два успешных парсинга, в базу попали только 23 новых отзыва
        assertThat(parsedCount("success") - successBefore).isEqualTo(2);
        assertThat(savedCount() - savedBefore).isEqualTo(TOTAL_REVIEWS);
        assertThat(meterRegistry.get("parser.book.duration").tag("result", "success").timer().count())
                .isGreaterThanOrEqualTo(2);
        assertThat(meterRegistry.get("parser.reviews.stored").gauge().value())
                .isEqualTo(reviewRepository.count());
    }

    @Test
    void countsFailedParsing() throws Exception {
        double errorsBefore = parsedCount("error");

        parseService.submit(String.valueOf(BROKEN_BOOK_ID));
        awaitFinished(BROKEN_BOOK_ID);

        assertThat(parsedCount("error") - errorsBefore).isEqualTo(1);
        assertThat(reviewRepository.findExternalIdsByArtId(BROKEN_BOOK_ID)).isEmpty();
    }

    @Test
    void validatesInput() throws Exception {
        mockMvc.perform(post("/api/parse").contentType(MediaType.APPLICATION_JSON).content("{\"url\": \"\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/parse").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\": \"https://www.litres.ru/\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/answer").param("sortBy", "nonsense"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void sameBookIsNotParsedTwiceConcurrently() throws Exception {
        stubSource.slow = true;
        try {
            assertThat(parseService.submit("555").status()).isEqualTo("QUEUED");
            assertThat(parseService.submit("https://www.litres.ru/book/a/b-555/").status())
                    .isEqualTo("ALREADY_RUNNING");
            awaitFinished(555);
        } finally {
            stubSource.slow = false;
        }
    }

    private void awaitFinished(long artId) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 15_000;
        while (parseService.isRunning(artId) && System.currentTimeMillis() < deadline) {
            Thread.sleep(50);
        }
        assertThat(parseService.isRunning(artId)).as("парсинг должен завершиться").isFalse();
    }

    private double parsedCount(String result) {
        return meterRegistry.get("parser.book.parsed").tag("result", result).counter().count();
    }

    private double savedCount() {
        return meterRegistry.get("parser.reviews.saved").counter().count();
    }

    @TestConfiguration
    static class StubConfig {
        @Bean
        @Primary
        StubSource stubSource() {
            return new StubSource();
        }
    }

    /** Источник-заглушка с курсорной пагинацией, как у ЛитРес. */
    static class StubSource implements ReviewSourceClient {

        volatile boolean slow;

        @Override
        public SourceReviewPage fetchReviews(long artId, String cursor, int limit) {
            if (artId == BROKEN_BOOK_ID) {
                throw new IllegalStateException("ЛитРес недоступен");
            }
            if (slow) {
                try {
                    Thread.sleep(300);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
            int offset = cursor == null ? 0 : Integer.parseInt(cursor);
            int end = Math.min(offset + limit, TOTAL_REVIEWS);
            List<SourceReview> reviews = new ArrayList<>();
            for (int i = offset; i < end; i++) {
                reviews.add(new SourceReview(String.valueOf(i), "<p>Отзыв номер " + i + "</p>",
                        "Читатель " + (i % 3), i % 5 + 1, String.format("2024-01-%02dT10:00:00", i + 1)));
            }
            return new SourceReviewPage(reviews, end < TOTAL_REVIEWS ? String.valueOf(end) : null);
        }
    }
}
