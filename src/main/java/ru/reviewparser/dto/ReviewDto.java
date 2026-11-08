package ru.reviewparser.dto;

import java.time.LocalDateTime;

import ru.reviewparser.entity.ReviewEntity;

public record ReviewDto(
        Long id,
        long artId,
        String author,
        Integer rating,
        String text,
        LocalDateTime publishedAt) {

    public static ReviewDto from(ReviewEntity entity) {
        return new ReviewDto(
                entity.getId(),
                entity.getArtId(),
                entity.getAuthorName(),
                entity.getRating(),
                entity.getText(),
                entity.getPublishedAt());
    }
}
