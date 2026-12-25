package pt.adrianojlt.modb.auth.repository;

import java.time.Instant;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import pt.adrianojlt.modb.auth.entity.DeviceCode;

public interface DeviceCodeRepository extends JpaRepository<DeviceCode, Long> {

    Optional<DeviceCode> findByUserCode(String userCode);

    Optional<DeviceCode> findByDeviceCodeHash(String deviceCodeHash);

    boolean existsByUserCode(String userCode);

    @Modifying
    @Query("delete from DeviceCode d where d.expiresAt < :cutoff")
    int deleteExpiredBefore(@Param("cutoff") Instant cutoff);
}
