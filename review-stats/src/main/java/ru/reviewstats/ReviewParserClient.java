package ru.reviewstats;

import java.time.Duration;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

/**
 * Клиент сервиса review-parser. Общей базы у сервисов нет — данные берутся только по HTTP.
 */
@Component
public class ReviewParserClient {

    private final RestTemplate restTemplate;

    public ReviewParserClient(RestTemplateBuilder builder, @Value("${stats.parser-base-url}") String baseUrl) {
        this.restTemplate = builder
                .rootUri(baseUrl)
                .connectTimeout(Duration.ofSeconds(2))
                .readTimeout(Duration.ofSeconds(5))
                .build();
    }

    public List<RatingCount> ratings(long artId) {
        RatingCount[] ratings = restTemplate.getForObject("/api/books/{artId}/ratings", RatingCount[].class, artId);
        return ratings == null ? List.of() : List.of(ratings);
    }
}
