package pt.adrianojlt.modb.telemetry.service;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pt.adrianojlt.modb.auth.repository.AuthExchangeCodeRepository;
import pt.adrianojlt.modb.auth.repository.DeviceCodeRepository;
import pt.adrianojlt.modb.telemetry.repository.InstallRepository;
import pt.adrianojlt.modb.telemetry.repository.TelemetryEventRepository;

@Service
public class RetentionCleanupService {

    private static final String DAILY_CLEANUP_CRON = "0 0 3 * * *";
    private static final String CLEANUP_TIMEZONE = "UTC";
    private static final Logger log = LoggerFactory.getLogger(RetentionCleanupService.class);

    private final Clock clock;
    private final int retentionDays;
    private final InstallRepository installRepository;
    private final DeviceCodeRepository deviceCodeRepository;
    private final TelemetryEventRepository telemetryEventRepository;
    private final AuthExchangeCodeRepository authExchangeCodeRepository;

    public RetentionCleanupService(
            Clock clock,
            InstallRepository installRepository,
            DeviceCodeRepository deviceCodeRepository,
            TelemetryEventRepository telemetryEventRepository,
            AuthExchangeCodeRepository authExchangeCodeRepository,
            @Value("${app.telemetry.retention-days:90}") int retentionDays) {
        this.clock = clock;
        this.retentionDays = retentionDays;
        this.installRepository = installRepository;
        this.deviceCodeRepository = deviceCodeRepository;
        this.telemetryEventRepository = telemetryEventRepository;
        this.authExchangeCodeRepository = authExchangeCodeRepository;
    }

    @Scheduled(cron = DAILY_CLEANUP_CRON, zone = CLEANUP_TIMEZONE)
    public void runScheduledCleanup() {
        cleanupExpiredData();
    }

    @Transactional
    public CleanupResult cleanupExpiredData() {
        Instant now = clock.instant();
        Instant telemetryCutoff = now.minus(retentionDays, ChronoUnit.DAYS);

        int deletedTelemetryEvents = telemetryEventRepository.deleteOlderThan(telemetryCutoff);
        int deletedInstalls = installRepository.deleteUnconfirmedNotSeenSince(telemetryCutoff);
        int deletedDeviceCodes = deviceCodeRepository.deleteExpiredBefore(now);
        int deletedExchangeCodes = authExchangeCodeRepository.deleteExpiredBefore(now);

        log.info(
                "retention_cleanup_completed telemetry_deleted={} installs_deleted={} device_codes_deleted={} exchange_codes_deleted={} retention_days={}",
                deletedTelemetryEvents,
                deletedInstalls,
                deletedDeviceCodes,
                deletedExchangeCodes,
                retentionDays);

        return new CleanupResult(
                deletedTelemetryEvents,
                deletedInstalls,
                deletedDeviceCodes,
                deletedExchangeCodes);
    }

    public record CleanupResult(
            int deletedTelemetryEvents,
            int deletedInstalls,
            int deletedDeviceCodes,
            int deletedExchangeCodes) {
    }
}
