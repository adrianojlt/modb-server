package pt.adrianojlt.modb.recommendation.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import pt.adrianojlt.modb.recommendation.entity.Recommendation;

public interface RecommendationRepository extends JpaRepository<Recommendation, Long> {

    @EntityGraph(attributePaths = "user")
    Page<Recommendation> findAllByOrderByRecommendedAtDescIdDesc(Pageable pageable);

    @EntityGraph(attributePaths = "recommendedBy")
    List<Recommendation> findByUserIdAndDismissedAtIsNullOrderByRecommendedAtDescIdDesc(Long userId);

    List<Recommendation> findByTitleIdAndUserIdIn(String titleId, Collection<Long> userIds);

    /** Writes only the date, so that it cannot undo a recommendation sent again at the same time. */
    @Modifying
    @Query("""
            update Recommendation r
            set r.dismissedAt = :dismissedAt
            where r.user.id = :userId
              and r.titleId = :titleId
              and r.dismissedAt is null
            """)
    int dismiss(
            @Param("userId") Long userId,
            @Param("titleId") String titleId,
            @Param("dismissedAt") Instant dismissedAt);

    /** Returns 0 when there is no such recommendation. */
    @Modifying
    @Query("delete from Recommendation r where r.id = :id")
    int deleteByRecommendationId(@Param("id") Long id);
}
