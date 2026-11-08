package ru.reviewparser.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ru.reviewparser.dto.PageResponse;
import ru.reviewparser.dto.ReviewDto;
import ru.reviewparser.service.ReviewFilter;
import ru.reviewparser.service.ReviewQueryService;

/**
 * Эндпоинт получения результатов.
 */
@RestController
public class AnswerController {

    private final ReviewQueryService queryService;

    public AnswerController(ReviewQueryService queryService) {
        this.queryService = queryService;
    }

    @GetMapping("/answer")
    public PageResponse<ReviewDto> answer(
            @RequestParam(required = false) Long artId,
            @RequestParam(required = false) Integer minRating,
            @RequestParam(required = false) Integer maxRating,
            @RequestParam(required = false) String author,
            @RequestParam(defaultValue = "date") String sortBy,
            @RequestParam(defaultValue = "desc") String order,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return queryService.find(new ReviewFilter(artId, minRating, maxRating, author, sortBy, order, page, size));
    }
}
