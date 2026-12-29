package ru.reviewparser.dto;

/**
 * Сколько отзывов книги имеют такую оценку. rating = null — отзывы без оценки.
 */
public record RatingCount(Integer rating, long count) {
}
