package pt.adrianojlt.modb.auth.repository;

import java.time.Instant;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import pt.adrianojlt.modb.auth.entity.AuthExchangeCode;

public interface AuthExchangeCodeRepository extends JpaRepository<AuthExchangeCode, Long> {

    Optional<AuthExchangeCode> findByCodeHash(String codeHash);

    @Modifying
    @Query("delete from AuthExchangeCode c where c.expiresAt < :cutoff")
    int deleteExpiredBefore(@Param("cutoff") Instant cutoff);
}
