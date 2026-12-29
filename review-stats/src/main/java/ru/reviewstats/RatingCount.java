package ru.reviewstats;

/**
 * Ответ review-parser: сколько отзывов имеют такую оценку. rating = null — без оценки.
 */
public record RatingCount(Integer rating, long count) {
}
