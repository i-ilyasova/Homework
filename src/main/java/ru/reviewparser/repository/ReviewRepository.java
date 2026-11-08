package ru.reviewparser.repository;

import java.util.List;
import java.util.Set;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ru.reviewparser.entity.ReviewEntity;

public interface ReviewRepository extends JpaRepository<ReviewEntity, Long> {

    @Query("select r.externalId from ReviewEntity r where r.artId = :artId")
    Set<String> findExternalIdsByArtId(@Param("artId") Long artId);

    @Query("select distinct r.artId from ReviewEntity r")
    List<Long> findAllArtIds();
}
