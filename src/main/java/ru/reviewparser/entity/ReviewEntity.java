package ru.reviewparser.entity;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

// отдельный индекс по art_id не нужен: он первый столбец уникального ключа uk_review_source
@Entity
@Table(name = "reviews",
        uniqueConstraints = @UniqueConstraint(name = "uk_review_source", columnNames = {"art_id", "external_id"}),
        indexes = {
                @Index(name = "idx_review_published", columnList = "published_at, id"),
                @Index(name = "idx_review_rating", columnList = "rating, id")
        })
public class ReviewEntity {

    // SEQUENCE, а не IDENTITY: с IDENTITY Hibernate не может собирать INSERT в пачки
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "review_seq")
    @SequenceGenerator(name = "review_seq", sequenceName = "review_seq", allocationSize = 50)
    private Long id;

    @Column(name = "external_id", nullable = false, length = 64)
    private String externalId;

    @Column(name = "art_id", nullable = false)
    private Long artId;

    @Column(name = "author_name")
    private String authorName;

    private Integer rating;

    // обычный VARCHAR: CLOB читался отдельным потоком на каждую строку
    @Column(name = "review_text", nullable = false, length = 1_000_000)
    private String text;

    @Column(name = "published_at")
    private LocalDateTime publishedAt;

    protected ReviewEntity() {
    }

    public ReviewEntity(String externalId, Long artId, String authorName,
                        Integer rating, String text, LocalDateTime publishedAt) {
        this.externalId = externalId;
        this.artId = artId;
        this.authorName = authorName;
        this.rating = rating;
        this.text = text;
        this.publishedAt = publishedAt;
    }

    public Long getId() { return id; }
    public String getExternalId() { return externalId; }
    public Long getArtId() { return artId; }
    public String getAuthorName() { return authorName; }
    public Integer getRating() { return rating; }
    public String getText() { return text; }
    public LocalDateTime getPublishedAt() { return publishedAt; }
}
