package ru.reviewparser.client;

/**
 * «Сырой» отзыв из источника: текст ещё содержит HTML-разметку.
 */
public record SourceReview(
        String externalId,
        String htmlText,
        String authorName,
        Integer rating,
        String createdAt) {
}
