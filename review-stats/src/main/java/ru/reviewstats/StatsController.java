package ru.reviewstats;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClientException;

@RestController
public class StatsController {

    private final ReviewParserClient parserClient;

    public StatsController(ReviewParserClient parserClient) {
        this.parserClient = parserClient;
    }

    /** Статистика оценок книги. */
    @GetMapping("/stats/{artId}")
    public BookStats stats(@PathVariable long artId) {
        return BookStats.of(artId, parserClient.ratings(artId));
    }

    @ExceptionHandler(RestClientException.class)
    @ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
    public ErrorResponse parserUnavailable() {
        return new ErrorResponse(503, "Сервис review-parser недоступен");
    }

    public record ErrorResponse(int status, String error) {
    }
}
