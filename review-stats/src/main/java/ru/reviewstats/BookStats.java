package ru.reviewstats;

import java.util.List;

/**
 * Статистика книги — собственная модель сервиса аналитики.
 *
 * @param reviews       всего отзывов
 * @param rated         из них с оценкой
 * @param averageRating средняя оценка, {@code null} — оценок нет
 * @param positiveShare доля оценок 4 и 5 (от 0 до 1), {@code null} — оценок нет
 */
public record BookStats(long artId, long reviews, long rated, Double averageRating, Double positiveShare) {

    private static final int POSITIVE_FROM = 4;

    static BookStats of(long artId, List<RatingCount> ratings) {
        long reviews = 0;
        long rated = 0;
        long sum = 0;
        long positive = 0;
        for (RatingCount item : ratings) {
            reviews += item.count();
            if (item.rating() == null) {
                continue;
            }
            rated += item.count();
            sum += item.rating() * item.count();
            if (item.rating() >= POSITIVE_FROM) {
                positive += item.count();
            }
        }
        return new BookStats(artId, reviews, rated,
                rated == 0 ? null : (double) sum / rated,
                rated == 0 ? null : (double) positive / rated);
    }
}
