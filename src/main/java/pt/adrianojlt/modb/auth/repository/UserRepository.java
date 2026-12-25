package pt.adrianojlt.modb.auth.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import pt.adrianojlt.modb.auth.entity.User;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmailIgnoreCase(String email);

    Optional<User> findByGoogleSub(String googleSub);

    boolean existsByEmailIgnoreCase(String email);
}
