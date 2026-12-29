package ru.reviewparser.repository;

import java.util.List;
import java.util.Set;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ru.reviewparser.dto.RatingCount;
import ru.reviewparser.entity.ReviewEntity;

public interface ReviewRepository extends JpaRepository<ReviewEntity, Long>,
        JpaSpecificationExecutor<ReviewEntity> {

    @Query("select r.externalId from ReviewEntity r where r.artId = :artId")
    Set<String> findExternalIdsByArtId(@Param("artId") Long artId);

    @Query("select distinct r.artId from ReviewEntity r")
    List<Long> findAllArtIds();

    @Query("select new ru.reviewparser.dto.RatingCount(r.rating, count(r)) from ReviewEntity r"
            + " where r.artId = :artId group by r.rating order by r.rating")
    List<RatingCount> countRatings(@Param("artId") Long artId);
}
