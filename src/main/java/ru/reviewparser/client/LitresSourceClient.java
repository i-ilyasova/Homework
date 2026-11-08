package ru.reviewparser.client;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Semaphore;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;
import org.springframework.web.util.UriUtils;
import ru.reviewparser.config.ParserProperties;

/**
 * Клиент публичного API ЛитРес (RestTemplate).
 * {@link Semaphore} ограничивает число одновременных запросов к сайту.
 */
@Component
public class LitresSourceClient implements ReviewSourceClient {

    private final RestTemplate restTemplate;
    private final ParserProperties properties;
    private final Semaphore requestPermits;

    public LitresSourceClient(RestTemplate sourceRestTemplate, ParserProperties properties) {
        this.restTemplate = sourceRestTemplate;
        this.properties = properties;
        this.requestPermits = new Semaphore(properties.maxConcurrentRequests());
    }

    @Override
    public SourceReviewPage fetchReviews(long artId, String cursor, int limit) {
        JsonNode payload = request(artId, cursor, limit).path("payload");
        List<SourceReview> reviews = new ArrayList<>();
        for (JsonNode item : payload.path("data")) {
            if (item.path("is_removed_by_moderator").asBoolean(false)) {
                continue;
            }
            reviews.add(new SourceReview(
                    item.path("id").asText(),
                    item.path("text").asText(""),
                    item.path("user_display_name").asText("Аноним"),
                    item.hasNonNull("item_rating") ? item.path("item_rating").asInt() : null,
                    item.path("created_at").asText(null)));
        }
        String nextCursor = extractCursor(payload.path("pagination").path("next_page").asText(null));
        return new SourceReviewPage(reviews, nextCursor);
    }

    /**
     * Запрос страницы отзывов. Не больше {@code maxConcurrentRequests} запросов одновременно,
     * после каждого — небольшая пауза, чтобы не перегружать сайт.
     */
    private JsonNode request(long artId, String cursor, int limit) {
        try {
            requestPermits.acquire();
            try {
                JsonNode root = cursor == null
                        ? restTemplate.getForObject("/api/arts/{id}/reviews?limit={limit}",
                                JsonNode.class, artId, limit)
                        : restTemplate.getForObject("/api/arts/{id}/reviews?limit={limit}&after={after}",
                                JsonNode.class, artId, limit, cursor);
                Thread.sleep(properties.requestDelayMs());
                if (root == null) {
                    throw new IllegalStateException("Пустой ответ ЛитРес для книги " + artId);
                }
                return root;
            } finally {
                requestPermits.release();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Запрос прерван", e);
        } catch (RestClientException e) {
            throw new IllegalStateException("Не удалось получить отзывы книги " + artId + ": " + e.getMessage(), e);
        }
    }

    /** Курсор следующей страницы лежит в параметре after ссылки next_page. */
    static String extractCursor(String nextPage) {
        if (nextPage == null || nextPage.isBlank() || "null".equals(nextPage)) {
            return null;
        }
        String raw = UriComponentsBuilder.fromUriString(nextPage).build()
                .getQueryParams().getFirst("after");
        return raw == null ? null : UriUtils.decode(raw, StandardCharsets.UTF_8);
    }
}
