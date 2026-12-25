package pt.adrianojlt.modb.sync.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import pt.adrianojlt.modb.sync.entity.UserSync;
import pt.adrianojlt.modb.sync.entity.UserSyncId;

public interface UserSyncRepository extends JpaRepository<UserSync, UserSyncId> {

    List<UserSync> findAllByIdUserIdOrderByIdSectionAsc(Long userId);

    @Query("select count(distinct s.id.userId) from UserSync s")
    long countDistinctUsers();

    @Query("""
            select s.id.userId as userId,
                   count(s) as sectionsCount,
                   max(s.updatedAt) as lastSyncAt
            from UserSync s
            where s.id.userId in :userIds
            group by s.id.userId
            """)
    List<UserSyncSummary> findSyncSummariesByUserIds(@Param("userIds") Collection<Long> userIds);

    interface UserSyncSummary {

        Long getUserId();

        long getSectionsCount();

        Instant getLastSyncAt();
    }
}
