package pt.adrianojlt.modb.auth.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import pt.adrianojlt.modb.auth.entity.AuthSession;

public interface AuthSessionRepository extends JpaRepository<AuthSession, Long> {

    Optional<AuthSession> findByRefreshTokenHash(String refreshTokenHash);

    @Query("""
            select s from AuthSession s
            join fetch s.user
            where s.user.id in :userIds
              and s.revokedAt is null
              and s.expiresAt > :now
            order by s.lastUsedAt desc, s.id desc
            """)
    List<AuthSession> findActiveByUserIds(@Param("userIds") Collection<Long> userIds, @Param("now") Instant now);
}
