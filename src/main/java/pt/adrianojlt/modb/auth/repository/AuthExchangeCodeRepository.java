package pt.adrianojlt.modb.auth.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import pt.adrianojlt.modb.auth.entity.AuthExchangeCode;

public interface AuthExchangeCodeRepository extends JpaRepository<AuthExchangeCode, Long> {

    Optional<AuthExchangeCode> findByCodeHash(String codeHash);
}
