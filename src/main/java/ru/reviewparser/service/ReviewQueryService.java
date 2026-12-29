package ru.reviewparser.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.reviewparser.dto.PageResponse;
import ru.reviewparser.dto.RatingCount;
import ru.reviewparser.dto.ReviewDto;
import ru.reviewparser.entity.ReviewEntity;
import ru.reviewparser.repository.ReviewRepository;

/**
 * Выборка отзывов из H2. Фильтрация, сортировка и пагинация выполняются в SQL,
 * поэтому из базы читается только одна страница, а не вся таблица.
 */
@Service
public class ReviewQueryService {

    private static final char ESCAPE = '!';

    private final ReviewRepository reviewRepository;

    public ReviewQueryService(ReviewRepository reviewRepository) {
        this.reviewRepository = reviewRepository;
    }

    @Transactional(readOnly = true)
    public PageResponse<ReviewDto> find(ReviewFilter filter) {
        Page<ReviewEntity> page = reviewRepository.findAll(buildSpecification(filter),
                PageRequest.of(filter.page(), filter.size(), buildSort(filter)));
        return new PageResponse<>(page.getContent().stream().map(ReviewDto::from).toList(),
                filter.page(), filter.size(), page.getTotalElements(), page.getTotalPages());
    }

    @Transactional(readOnly = true)
    public List<RatingCount> countRatings(long artId) {
        return reviewRepository.countRatings(artId);
    }

    private static Specification<ReviewEntity> buildSpecification(ReviewFilter filter) {
        return (review, query, cb) -> {
            List<Predicate> conditions = new ArrayList<>();
            if (filter.artId() != null) {
                conditions.add(cb.equal(review.get("artId"), filter.artId()));
            }
            if (filter.minRating() != null) {
                conditions.add(cb.greaterThanOrEqualTo(review.get("rating"), filter.minRating()));
            }
            if (filter.maxRating() != null) {
                conditions.add(cb.lessThanOrEqualTo(review.get("rating"), filter.maxRating()));
            }
            if (filter.author() != null && !filter.author().isBlank()) {
                conditions.add(cb.like(cb.lower(review.get("authorName")),
                        "%" + escape(filter.author().toLowerCase(Locale.ROOT)) + "%", ESCAPE));
            }
            return cb.and(conditions.toArray(Predicate[]::new));
        };
    }

    private static Sort buildSort(ReviewFilter filter) {
        Sort.Order order = switch (filter.sortBy()) {
            case "rating" -> Sort.Order.by("rating");
            case "author" -> Sort.Order.by("authorName").ignoreCase();
            default -> Sort.Order.by("publishedAt");
        };
        Sort.Direction direction = Sort.Direction.fromString(filter.order());
        // id — стабильный порядок при равных значениях; направление то же, чтобы сортировал индекс
        return Sort.by(order.with(direction), Sort.Order.by("id").with(direction));
    }

    /** Символы % и _ в имени автора ищутся как обычный текст, а не как шаблон LIKE. */
    private static String escape(String text) {
        return text.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }
}
