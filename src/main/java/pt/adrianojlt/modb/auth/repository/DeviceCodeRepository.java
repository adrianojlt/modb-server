package pt.adrianojlt.modb.auth.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import pt.adrianojlt.modb.auth.entity.DeviceCode;

public interface DeviceCodeRepository extends JpaRepository<DeviceCode, Long> {

    Optional<DeviceCode> findByUserCode(String userCode);

    Optional<DeviceCode> findByDeviceCodeHash(String deviceCodeHash);

    boolean existsByUserCode(String userCode);
}
