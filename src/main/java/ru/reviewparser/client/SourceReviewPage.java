package ru.reviewparser.client;

import java.util.List;

/**
 * Одна страница отзывов. nextCursor == null — страниц больше нет.
 */
public record SourceReviewPage(List<SourceReview> reviews, String nextCursor) {

    public boolean hasNext() {
        return nextCursor != null && !nextCursor.isBlank();
    }
}
