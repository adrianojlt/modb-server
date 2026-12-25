package pt.adrianojlt.modb.auth.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import pt.adrianojlt.modb.auth.entity.AuthSession;

public interface AuthSessionRepository extends JpaRepository<AuthSession, Long> {

    Optional<AuthSession> findByRefreshTokenHash(String refreshTokenHash);
}
