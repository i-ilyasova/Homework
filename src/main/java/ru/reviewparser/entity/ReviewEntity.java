package ru.reviewparser.entity;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(name = "reviews",
        uniqueConstraints = @UniqueConstraint(name = "uk_review_source", columnNames = {"art_id", "external_id"}))
public class ReviewEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "external_id", nullable = false, length = 64)
    private String externalId;

    @Column(name = "art_id", nullable = false)
    private Long artId;

    @Column(name = "author_name")
    private String authorName;

    private Integer rating;

    @Lob
    @Column(name = "review_text", nullable = false)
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
