package pt.adrianojlt.modb.telemetry.repository;

import java.time.Instant;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import pt.adrianojlt.modb.telemetry.entity.TelemetryEvent;

public interface TelemetryEventRepository
        extends JpaRepository<TelemetryEvent, Long>, JpaSpecificationExecutor<TelemetryEvent> {

    List<TelemetryEvent> findByCreatedAtGreaterThanEqualOrderByCreatedAtAsc(Instant since);

    @Query("""
            select e from TelemetryEvent e
            where e.createdAt >= :since
              and e.installId in (select i.installId from Install i where i.confirmedAt is not null)
            order by e.createdAt asc
            """)
    List<TelemetryEvent> findFromConfirmedInstallsSince(@Param("since") Instant since);

    @Modifying
    @Query("delete from TelemetryEvent e where e.createdAt < :cutoff")
    int deleteOlderThan(@Param("cutoff") Instant cutoff);
}
