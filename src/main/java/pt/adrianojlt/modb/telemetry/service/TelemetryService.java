package pt.adrianojlt.modb.telemetry.service;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.MissingNode;

import pt.adrianojlt.modb.common.exception.InvalidTelemetryEventException;
import pt.adrianojlt.modb.common.exception.TelemetryRateLimitExceededException;
import pt.adrianojlt.modb.telemetry.dto.InstallActivity;
import pt.adrianojlt.modb.telemetry.dto.TelemetryBatchRequest;
import pt.adrianojlt.modb.telemetry.dto.TelemetryBatchResponse;
import pt.adrianojlt.modb.telemetry.dto.TelemetryEventInput;
import pt.adrianojlt.modb.telemetry.entity.TelemetryDeviceType;
import pt.adrianojlt.modb.telemetry.entity.TelemetryEvent;
import pt.adrianojlt.modb.telemetry.entity.TelemetryEventType;
import pt.adrianojlt.modb.telemetry.entity.TelemetryOutcome;
import pt.adrianojlt.modb.telemetry.repository.InstallRepository;
import pt.adrianojlt.modb.telemetry.repository.TelemetryEventRepository;

@Service
public class TelemetryService {

    public static final int MAX_BATCH_SIZE = 50;
    public static final int MAX_META_BYTES = 4096;

    private static final int MAX_TARGET_LENGTH = 255;
    private static final int MAX_APP_VERSION_LENGTH = 64;
    private static final int MAX_IP_LENGTH = 45;
    private static final int MAX_USER_NAME_LENGTH = 60;
    private static final int MAX_INSTALL_TEXT_LENGTH = 120;
    private static final String META_FIELD_INSTALL = "install";
    private static final Pattern INSTALL_ID_PATTERN = Pattern.compile("[A-Za-z0-9._-]{1,64}");
    private static final Set<String> INSTALL_INFO_EVENT_TYPES = Set.of(
            TelemetryEventType.APP_OPEN.value(),
            TelemetryEventType.INSTALL_INFO.value());
    private static final Logger log = LoggerFactory.getLogger(TelemetryService.class);

    private final Clock clock;
    private final ObjectMapper objectMapper;
    private final InstallRepository installRepository;
    private final TelemetryRateLimiter rateLimiter;
    private final TelemetryEventRepository telemetryEventRepository;

    public TelemetryService(
            Clock clock,
            ObjectMapper objectMapper,
            InstallRepository installRepository,
            TelemetryRateLimiter rateLimiter,
            TelemetryEventRepository telemetryEventRepository) {
        this.clock = clock;
        this.rateLimiter = rateLimiter;
        this.objectMapper = objectMapper;
        this.installRepository = installRepository;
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
        // Sorted, so that two simultaneous batches lock the installs they share in the same order.
        Map<String, InstallActivity> activityByInstall = new TreeMap<>();

        for (TelemetryEventInput input : request.events()) {
            TelemetryEvent entity = toValidatedEntity(input, userId, now);
            entities.add(entity);
            eventsPerInstall.merge(entity.getInstallId(), 1, Integer::sum);
            activityByInstall.merge(
                    entity.getInstallId(),
                    toInstallActivity(entity, input.meta(), clientIp),
                    InstallActivity::mergedWith);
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
        activityByInstall.values().forEach(installRepository::recordActivity);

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

        TelemetryEventType eventType = TelemetryEventType.fromValue(input.eventType());
        String installId = requireInstallId(input.installId());
        TelemetryOutcome outcome = TelemetryOutcome.fromValue(input.outcome());
        TelemetryDeviceType deviceType = TelemetryDeviceType.fromValue(input.deviceType());
        String target = normalizeOptional(input.target(), "target", MAX_TARGET_LENGTH);
        String appVersion = normalizeOptional(input.appVersion(), "appVersion", MAX_APP_VERSION_LENGTH);
        String serializedMeta = serializeAndValidateMeta(input.meta());

        return new TelemetryEvent(
                now,
                eventType.value(),
                outcome.value(),
                target,
                appVersion,
                deviceType.value(),
                installId,
                userId,
                serializedMeta);
    }

    private InstallActivity toInstallActivity(TelemetryEvent event, JsonNode meta, String clientIp) {
        boolean carriesInfo = meta != null && INSTALL_INFO_EVENT_TYPES.contains(event.getEventType());
        JsonNode info = carriesInfo ? meta.path(META_FIELD_INSTALL) : MissingNode.getInstance();

        return new InstallActivity(
                event.getInstallId(),
                readInstallText(info, "userName", MAX_USER_NAME_LENGTH),
                readInstallText(info, "androidId", MAX_INSTALL_TEXT_LENGTH),
                readInstallText(info, "deviceName", MAX_INSTALL_TEXT_LENGTH),
                readInstallText(info, "manufacturer", MAX_INSTALL_TEXT_LENGTH),
                readInstallText(info, "model", MAX_INSTALL_TEXT_LENGTH),
                event.getAppVersion(),
                event.getDeviceType(),
                cut(clientIp, MAX_IP_LENGTH),
                event.getUserId(),
                info.isObject() ? info.toString() : null,
                event.getCreatedAt());
    }

    /** Never fails: a missing, blank or non-text field is {@code null}, and a long text is cut. */
    private String readInstallText(JsonNode info, String fieldName, int maxLength) {
        JsonNode field = info.path(fieldName);
        String text = field.isTextual() ? field.asText().trim() : "";

        return text.isBlank() ? null : cut(text, maxLength);
    }

    private String cut(String text, int maxLength) {
        if (text.length() <= maxLength) {
            return text;
        }

        int end = Character.isHighSurrogate(text.charAt(maxLength - 1)) ? maxLength - 1 : maxLength;

        return text.substring(0, end);
    }

    private String requireInstallId(String value) {
        String trimmed = value == null ? "" : value.trim();

        if (!INSTALL_ID_PATTERN.matcher(trimmed).matches()) {
            throw new InvalidTelemetryEventException("installId must match " + INSTALL_ID_PATTERN.pattern());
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
