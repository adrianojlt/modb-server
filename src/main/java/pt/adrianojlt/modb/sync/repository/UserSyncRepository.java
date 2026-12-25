package pt.adrianojlt.modb.sync.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import pt.adrianojlt.modb.sync.entity.UserSync;
import pt.adrianojlt.modb.sync.entity.UserSyncId;

public interface UserSyncRepository extends JpaRepository<UserSync, UserSyncId> {

    List<UserSync> findAllByIdUserIdOrderByIdSectionAsc(Long userId);
}
