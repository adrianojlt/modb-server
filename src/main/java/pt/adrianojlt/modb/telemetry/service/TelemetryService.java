package pt.adrianojlt.modb.telemetry.service;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import pt.adrianojlt.modb.common.exception.InvalidTelemetryEventException;
import pt.adrianojlt.modb.common.exception.TelemetryRateLimitExceededException;
import pt.adrianojlt.modb.telemetry.dto.TelemetryBatchRequest;
import pt.adrianojlt.modb.telemetry.dto.TelemetryBatchResponse;
import pt.adrianojlt.modb.telemetry.dto.TelemetryEventInput;
import pt.adrianojlt.modb.telemetry.entity.TelemetryDeviceType;
import pt.adrianojlt.modb.telemetry.entity.TelemetryEvent;
import pt.adrianojlt.modb.telemetry.entity.TelemetryOutcome;
import pt.adrianojlt.modb.telemetry.repository.TelemetryEventRepository;

@Service
public class TelemetryService {

    public static final int MAX_BATCH_SIZE = 50;
    public static final int MAX_META_BYTES = 4096;

    private static final int MAX_TARGET_LENGTH = 255;
    private static final int MAX_EVENT_TYPE_LENGTH = 64;
    private static final int MAX_INSTALL_ID_LENGTH = 64;
    private static final int MAX_APP_VERSION_LENGTH = 64;
    private static final Logger log = LoggerFactory.getLogger(TelemetryService.class);

    private final Clock clock;
    private final ObjectMapper objectMapper;
    private final TelemetryRateLimiter rateLimiter;
    private final TelemetryEventRepository telemetryEventRepository;

    public TelemetryService(
            Clock clock,
            ObjectMapper objectMapper,
            TelemetryRateLimiter rateLimiter,
            TelemetryEventRepository telemetryEventRepository) {
        this.clock = clock;
        this.rateLimiter = rateLimiter;
        this.objectMapper = objectMapper;
        this.telemetryEventRepository = telemetryEventRepository;
    }

    @Transactional
    public TelemetryBatchResponse ingest(
            TelemetryBatchRequest request,
            Long userId,
            String clientIp) {
        if (request == null || request.events() == null || request.events().isEmpty()) {
            throw new InvalidTelemetryEventException("Telemetry batch must contain at least 1 event");
        }

        if (request.events().size() > MAX_BATCH_SIZE) {
            throw new InvalidTelemetryEventException(
                    "Telemetry batch exceeds maximum size of " + MAX_BATCH_SIZE);
        }

        Instant now = clock.instant();
        List<TelemetryEvent> entities = new ArrayList<>(request.events().size());
        Map<String, Integer> eventsPerInstall = new LinkedHashMap<>();

        for (TelemetryEventInput input : request.events()) {
            TelemetryEvent entity = toValidatedEntity(input, userId, now);
            entities.add(entity);
            eventsPerInstall.merge(entity.getInstallId(), 1, Integer::sum);
        }

        if (!rateLimiter.tryAcquire(clientIp, eventsPerInstall)) {
            log.warn(
                    "telemetry_rate_limited ip={} batch_size={} distinct_installs={}",
                    clientIp,
                    entities.size(),
                    eventsPerInstall.size());
            throw new TelemetryRateLimitExceededException();
        }

        telemetryEventRepository.saveAll(entities);

        log.info(
                "telemetry_ingested count={} authenticated={} user_id={}",
                entities.size(),
                userId != null,
                userId);

        return new TelemetryBatchResponse(entities.size());
    }

    private TelemetryEvent toValidatedEntity(
            TelemetryEventInput input,
            Long userId,
            Instant now) {
        if (input == null) {
            throw new InvalidTelemetryEventException("Telemetry event entry must not be null");
        }

        String eventType = requireText(input.eventType(), "eventType", MAX_EVENT_TYPE_LENGTH);
        String installId = requireText(input.installId(), "installId", MAX_INSTALL_ID_LENGTH);
        TelemetryOutcome outcome = TelemetryOutcome.fromValue(input.outcome());
        TelemetryDeviceType deviceType = TelemetryDeviceType.fromValue(input.deviceType());
        String target = normalizeOptional(input.target(), "target", MAX_TARGET_LENGTH);
        String appVersion = normalizeOptional(input.appVersion(), "appVersion", MAX_APP_VERSION_LENGTH);
        String serializedMeta = serializeAndValidateMeta(input.meta());

        return new TelemetryEvent(
                now,
                eventType,
                outcome.value(),
                target,
                appVersion,
                deviceType.value(),
                installId,
                userId,
                serializedMeta);
    }

    private String requireText(String value, String fieldName, int maxLength) {
        if (value == null || value.isBlank()) {
            throw new InvalidTelemetryEventException(fieldName + " must not be blank");
        }

        String trimmed = value.trim();

        if (trimmed.length() > maxLength) {
            throw new InvalidTelemetryEventException(
                    fieldName + " exceeds maximum length of " + maxLength);
        }

        return trimmed;
    }

    private String normalizeOptional(String value, String fieldName, int maxLength) {
        if (value == null) {
            return null;
        }

        String trimmed = value.trim();

        if (trimmed.isEmpty()) {
            return null;
        }

        if (trimmed.length() > maxLength) {
            throw new InvalidTelemetryEventException(
                    fieldName + " exceeds maximum length of " + maxLength);
        }

        return trimmed;
    }

    private String serializeAndValidateMeta(JsonNode meta) {
        if (meta == null || meta.isNull() || meta.isMissingNode()) {
            return null;
        }

        String serialized;

        try {
            serialized = objectMapper.writeValueAsString(meta);
        } catch (JsonProcessingException ex) {
            throw new InvalidTelemetryEventException("Failed to serialize telemetry meta JSON");
        }

        int byteLength = serialized.getBytes(StandardCharsets.UTF_8).length;

        if (byteLength > MAX_META_BYTES) {
            throw new InvalidTelemetryEventException(
                    "Telemetry meta exceeds maximum size of " + MAX_META_BYTES + " bytes");
        }

        return serialized;
    }
}
