package pt.adrianojlt.modb.sync.service;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import pt.adrianojlt.modb.auth.entity.User;
import pt.adrianojlt.modb.auth.repository.UserRepository;
import pt.adrianojlt.modb.common.exception.InvalidSyncPayloadException;
import pt.adrianojlt.modb.common.exception.StaleSyncSectionException;
import pt.adrianojlt.modb.common.exception.UserNotFoundException;
import pt.adrianojlt.modb.sync.dto.BulkSyncRequest;
import pt.adrianojlt.modb.sync.dto.BulkSyncResponse;
import pt.adrianojlt.modb.sync.dto.SyncResponse;
import pt.adrianojlt.modb.sync.dto.SyncSectionPayload;
import pt.adrianojlt.modb.sync.dto.SyncSectionUpdateRequest;
import pt.adrianojlt.modb.sync.dto.SyncSectionUpdateResponse;
import pt.adrianojlt.modb.sync.entity.SyncSection;
import pt.adrianojlt.modb.sync.entity.UserSync;
import pt.adrianojlt.modb.sync.entity.UserSyncId;
import pt.adrianojlt.modb.sync.repository.UserSyncRepository;

@Service
public class SyncService {

    public static final int MAX_SECTION_PAYLOAD_BYTES = 512 * 1024;
    public static final int MAX_BULK_PAYLOAD_BYTES = 2 * 1024 * 1024;

    private static final Logger log = LoggerFactory.getLogger(SyncService.class);

    private final Clock clock;
    private final ObjectMapper objectMapper;
    private final UserRepository userRepository;
    private final UserSyncRepository userSyncRepository;

    public SyncService(
            Clock clock,
            ObjectMapper objectMapper,
            UserRepository userRepository,
            UserSyncRepository userSyncRepository) {
        this.clock = clock;
        this.objectMapper = objectMapper;
        this.userRepository = userRepository;
        this.userSyncRepository = userSyncRepository;
    }

    @Transactional(readOnly = true)
    public SyncResponse getSyncState(Long userId) {
        List<UserSync> entries = userSyncRepository.findAllByIdUserIdOrderByIdSectionAsc(userId);
        Map<String, SyncSectionPayload> sections = new LinkedHashMap<>();

        for (UserSync entry : entries) {
            JsonNode payload = deserializePayload(entry.getId().getSection(), entry.getPayload());
            long updatedAt = entry.getUpdatedAt().toEpochMilli();
            sections.put(entry.getId().getSection(), new SyncSectionPayload(payload, updatedAt));
        }

        return new SyncResponse(sections);
    }

    @Transactional
    public SyncSectionUpdateResponse updateSection(
            Long userId,
            String rawSection,
            SyncSectionUpdateRequest request) {
        SyncSection section = SyncSection.fromKey(rawSection);
        String serializedPayload = validateAndSerializePayload(section.key(), request.payload());
        int byteLength = serializedPayload.getBytes(StandardCharsets.UTF_8).length;

        User user = userRepository.findForUpdateById(userId)
                .orElseThrow(UserNotFoundException::new);

        if (request.baseUpdatedAt() != null) {
            requireCurrentVersion(userId, section, request.baseUpdatedAt());
        }

        Instant now = clock.instant().truncatedTo(ChronoUnit.MILLIS);

        Instant updatedAt = upsertSection(
                userId,
                section,
                serializedPayload,
                now);
        user.markSeen(now);
        userRepository.save(user);

        log.info(
                "sync_section_updated user_id={} section={} bytes={}",
                userId,
                section.key(),
                byteLength);

        return new SyncSectionUpdateResponse(section.key(), updatedAt.toEpochMilli());
    }

    @Transactional
    public BulkSyncResponse bulkUpdate(Long userId, BulkSyncRequest request) {
        Map<SyncSection, String> validatedPayloads = new LinkedHashMap<>();
        long totalBytes = 0L;

        for (Map.Entry<String, JsonNode> entry : request.sections().entrySet()) {
            SyncSection section = SyncSection.fromKey(entry.getKey());
            String serializedPayload = validateAndSerializePayload(section.key(), entry.getValue());
            totalBytes += serializedPayload.getBytes(StandardCharsets.UTF_8).length;

            if (totalBytes > MAX_BULK_PAYLOAD_BYTES) {
                throw new InvalidSyncPayloadException(
                        "Bulk sync payload exceeds maximum size of " + MAX_BULK_PAYLOAD_BYTES + " bytes");
            }

            validatedPayloads.put(section, serializedPayload);
        }

        User user = userRepository.findForUpdateById(userId)
                .orElseThrow(UserNotFoundException::new);
        Instant now = clock.instant().truncatedTo(ChronoUnit.MILLIS);
        Map<String, Long> updatedSections = new LinkedHashMap<>();

        for (Map.Entry<SyncSection, String> entry : validatedPayloads.entrySet()) {
            Instant updatedAt = upsertSection(
                    userId,
                    entry.getKey(),
                    entry.getValue(),
                    now);
            updatedSections.put(entry.getKey().key(), updatedAt.toEpochMilli());
        }

        user.markSeen(now);
        userRepository.save(user);

        log.info(
                "sync_bulk_updated user_id={} sections={} total_bytes={}",
                userId,
                validatedPayloads.size(),
                totalBytes);

        return new BulkSyncResponse(updatedSections);
    }

    @Transactional(readOnly = true)
    public Optional<JsonNode> findPayload(Long userId, SyncSection section) {
        return userSyncRepository.findById(new UserSyncId(userId, section.key()))
                .map(entry -> deserializePayload(section.key(), entry.getPayload()));
    }

    /** Reads a section that the same transaction will write. It locks the user, as the row may not exist yet. */
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<JsonNode> findPayloadForUpdate(Long userId, SyncSection section) {
        userRepository.findForUpdateById(userId)
                .orElseThrow(UserNotFoundException::new);

        return findPayload(userId, section);
    }

    /** Writes a section read with {@link #findPayloadForUpdate} in the same transaction. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void writePayload(Long userId, SyncSection section, JsonNode payload) {
        String serializedPayload = validateAndSerializePayload(section.key(), payload);
        Instant now = clock.instant().truncatedTo(ChronoUnit.MILLIS);

        upsertSection(
                userId,
                section,
                serializedPayload,
                now);
    }

    /** Must run with the user locked, so that the version cannot change before the write. */
    private void requireCurrentVersion(Long userId, SyncSection section, long baseUpdatedAt) {
        boolean stale = userSyncRepository.findById(new UserSyncId(userId, section.key()))
                .filter(stored -> stored.getUpdatedAt().toEpochMilli() != baseUpdatedAt)
                .isPresent();

        if (stale) {
            throw new StaleSyncSectionException(section.key());
        }
    }

    /**
     * Returns the time stored. It is always after the previous one, even with a clock that did not advance: the app
     * ignores a section that is not newer than the last one it saw.
     */
    private Instant upsertSection(
            Long userId,
            SyncSection section,
            String serializedPayload,
            Instant now) {
        UserSyncId id = new UserSyncId(userId, section.key());
        UserSync entity = userSyncRepository.findById(id)
                .map(existing -> {
                    existing.updatePayload(serializedPayload, laterOf(now, existing.getUpdatedAt().plusMillis(1)));
                    return existing;
                })
                .orElseGet(() -> new UserSync(id, serializedPayload, now));

        return userSyncRepository.save(entity).getUpdatedAt();
    }

    private Instant laterOf(Instant first, Instant second) {
        return first.isAfter(second) ? first : second;
    }

    private String validateAndSerializePayload(String sectionKey, JsonNode payload) {
        if (payload == null || payload.isNull() || payload.isMissingNode()) {
            throw new InvalidSyncPayloadException("Payload must not be null for section: " + sectionKey);
        }

        String serialized = serializePayload(sectionKey, payload);
        int byteLength = serialized.getBytes(StandardCharsets.UTF_8).length;

        if (byteLength > MAX_SECTION_PAYLOAD_BYTES) {
            throw new InvalidSyncPayloadException(
                    "Payload for section " + sectionKey + " exceeds maximum size of "
                            + MAX_SECTION_PAYLOAD_BYTES + " bytes");
        }

        return serialized;
    }

    private String serializePayload(String sectionKey, JsonNode payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException ex) {
            throw new InvalidSyncPayloadException("Failed to serialize JSON payload for section: " + sectionKey);
        }
    }

    private JsonNode deserializePayload(String sectionKey, String rawJson) {
        try {
            return objectMapper.readTree(rawJson);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Corrupt stored sync JSON for section: " + sectionKey, ex);
        }
    }
}
