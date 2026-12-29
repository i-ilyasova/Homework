package ru.reviewparser.controller;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import ru.reviewparser.dto.RatingCount;
import ru.reviewparser.service.ReviewQueryService;

/**
 * Оценки книги для других сервисов (контракт с review-stats).
 */
@RestController
public class RatingController {

    private final ReviewQueryService queryService;

    public RatingController(ReviewQueryService queryService) {
        this.queryService = queryService;
    }

    @GetMapping("/api/books/{artId}/ratings")
    public List<RatingCount> ratings(@PathVariable long artId) {
        return queryService.countRatings(artId);
    }
}
