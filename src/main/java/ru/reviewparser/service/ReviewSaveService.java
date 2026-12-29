package ru.reviewparser.service;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.reviewparser.dto.ReviewDto;
import ru.reviewparser.entity.ReviewEntity;
import ru.reviewparser.repository.ReviewRepository;

/**
 * Запись отзывов книги в H2 одной транзакцией: либо сохраняются все новые отзывы, либо ни одного.
 */
@Service
public class ReviewSaveService {

    private final ReviewRepository reviewRepository;

    public ReviewSaveService(ReviewRepository reviewRepository) {
        this.reviewRepository = reviewRepository;
    }

    /**
     * Сохраняет только отзывы, которых в базе ещё нет (при повторном парсинге).
     * Известные ID загружаются одним запросом в HashSet, а не проверяются по одному (это было бы N+1).
     */
    @Transactional
    public List<ReviewDto> saveNew(long artId, Collection<ReviewEntity> parsed) {
        Set<String> known = new HashSet<>(reviewRepository.findExternalIdsByArtId(artId));
        List<ReviewEntity> fresh = parsed.stream()
                .filter(review -> known.add(review.getExternalId()))
                .toList();
        return reviewRepository.saveAll(fresh).stream()
                .map(ReviewDto::from)
                .toList();
    }
}
