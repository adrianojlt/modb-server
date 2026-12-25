package pt.adrianojlt.modb.telemetry.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;
import pt.adrianojlt.modb.telemetry.dto.InstallActivity;
import pt.adrianojlt.modb.telemetry.entity.Install;

public interface InstallRepository extends JpaRepository<Install, Long> {

    /**
     * Creates the install or refreshes it, in one statement: with a read followed by an insert, two simultaneous
     * first batches of an install would break the unique key and one of them would be lost.
     */
    @Modifying
    @Query(nativeQuery = true, value = """
            INSERT INTO installs (
                install_id, user_name, android_id, device_name, manufacturer, model, app_version,
                device_type, last_ip, user_id, info, first_seen_at, last_seen_at)
            VALUES (
                :#{#activity.installId}, :#{#activity.userName}, :#{#activity.androidId},
                :#{#activity.deviceName}, :#{#activity.manufacturer}, :#{#activity.model},
                :#{#activity.appVersion}, :#{#activity.deviceType}, :#{#activity.lastIp},
                :#{#activity.userId}, :#{#activity.info}, :#{#activity.seenAt}, :#{#activity.seenAt})
            ON DUPLICATE KEY UPDATE
                user_name = COALESCE(VALUES(user_name), user_name),
                android_id = COALESCE(VALUES(android_id), android_id),
                device_name = COALESCE(VALUES(device_name), device_name),
                manufacturer = COALESCE(VALUES(manufacturer), manufacturer),
                model = COALESCE(VALUES(model), model),
                app_version = COALESCE(VALUES(app_version), app_version),
                device_type = VALUES(device_type),
                last_ip = VALUES(last_ip),
                user_id = COALESCE(VALUES(user_id), user_id),
                info = COALESCE(VALUES(info), info),
                last_seen_at = VALUES(last_seen_at)
            """)
    void recordActivity(@Param("activity") InstallActivity activity);

    Optional<Install> findByInstallId(String installId);

    /** Locks the row, so that saving it cannot undo a batch ingested in the meantime. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Install i where i.installId = :installId")
    Optional<Install> findForUpdateByInstallId(@Param("installId") String installId);

    List<Install> findByInstallIdIn(Collection<String> installIds);

    List<Install> findByUserIdInOrderByLastSeenAtDescIdDesc(Collection<Long> userIds);

    List<Install> findByAndroidIdAndInstallIdNotOrderByLastSeenAtDescIdDesc(String androidId, String installId);

    @Query("""
            select i from Install i
            where (:includeUnconfirmed = true and i.confirmedAt is null)
               or (:includeConfirmed = true and i.confirmedAt is not null)
            order by case when i.confirmedAt is null then 0 else 1 end, i.lastSeenAt desc, i.id desc
            """)
    Page<Install> findPage(
            @Param("includeUnconfirmed") boolean includeUnconfirmed,
            @Param("includeConfirmed") boolean includeConfirmed,
            Pageable pageable);

    long countByConfirmedAtIsNull();

    @Modifying
    @Query("delete from Install i where i.confirmedAt is null and i.lastSeenAt < :cutoff")
    int deleteUnconfirmedNotSeenSince(@Param("cutoff") Instant cutoff);
}
