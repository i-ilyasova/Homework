package ru.reviewparser.client;

/**
 * Источник отзывов. Реализация по умолчанию — {@link LitresSourceClient}.
 */
public interface ReviewSourceClient {

    SourceReviewPage fetchReviews(long artId, String cursor, int limit);
}
