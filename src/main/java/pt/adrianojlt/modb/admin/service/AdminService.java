package pt.adrianojlt.modb.admin.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.persistence.criteria.Predicate;
import pt.adrianojlt.modb.admin.dto.AdminEventItem;
import pt.adrianojlt.modb.admin.dto.AdminInstallDetailResponse;
import pt.adrianojlt.modb.admin.dto.AdminInstallItem;
import pt.adrianojlt.modb.admin.dto.AdminInstallSummary;
import pt.adrianojlt.modb.admin.dto.AdminInstallUpdateRequest;
import pt.adrianojlt.modb.admin.dto.AdminOverviewResponse;
import pt.adrianojlt.modb.admin.dto.AdminSessionItem;
import pt.adrianojlt.modb.admin.dto.AdminUserItem;
import pt.adrianojlt.modb.admin.dto.DailyActivityItem;
import pt.adrianojlt.modb.admin.dto.DeviceBreakdownResponse;
import pt.adrianojlt.modb.admin.dto.InstallStatus;
import pt.adrianojlt.modb.admin.dto.PagedResponse;
import pt.adrianojlt.modb.admin.dto.TvHealthItem;
import pt.adrianojlt.modb.admin.dto.VersionBreakdownItem;
import pt.adrianojlt.modb.admin.dto.VodHealthItem;
import pt.adrianojlt.modb.auth.entity.AuthSession;
import pt.adrianojlt.modb.auth.entity.User;
import pt.adrianojlt.modb.auth.entity.UserRole;
import pt.adrianojlt.modb.auth.repository.AuthSessionRepository;
import pt.adrianojlt.modb.auth.repository.UserRepository;
import pt.adrianojlt.modb.common.exception.AuthSessionNotFoundException;
import pt.adrianojlt.modb.common.exception.InstallNotFoundException;
import pt.adrianojlt.modb.common.exception.UserNotFoundException;
import pt.adrianojlt.modb.sync.repository.UserSyncRepository;
import pt.adrianojlt.modb.sync.repository.UserSyncRepository.UserSyncSummary;
import pt.adrianojlt.modb.telemetry.entity.Install;
import pt.adrianojlt.modb.telemetry.entity.TelemetryDeviceType;
import pt.adrianojlt.modb.telemetry.entity.TelemetryEvent;
import pt.adrianojlt.modb.telemetry.entity.TelemetryOutcome;
import pt.adrianojlt.modb.telemetry.repository.InstallRepository;
import pt.adrianojlt.modb.telemetry.repository.TelemetryEventRepository;

@Service
public class AdminService {

    private static final int MIN_DAYS = 1;
    private static final int MAX_DAYS = 90;
    private static final int MAX_PAGE_SIZE = 200;
    private static final int MAX_TV_HEALTH_ITEMS = 50;
    private static final char LIKE_ESCAPE_CHAR = '\\';
    private static final String UNKNOWN_VERSION = "unknown";
    private static final String DEBUG_VERSION_SUFFIX = "-debug";
    private static final String FIELD_ID = "id";
    private static final String FIELD_TARGET = "target";
    private static final String FIELD_OUTCOME = "outcome";
    private static final String FIELD_CREATED_AT = "createdAt";
    private static final String FIELD_EVENT_TYPE = "eventType";
    private static final String FIELD_INSTALL_ID = "installId";
    private static final String FIELD_APP_VERSION = "appVersion";
    private static final String FIELD_DEVICE_TYPE = "deviceType";
    private static final String META_FIELD_NAME = "name";
    private static final String META_FIELD_CHANNEL_NAME = "channelName";
    private static final Set<String> TV_EVENT_TYPES = Set.of("tv_play_ok", "tv_play_error");
    private static final Set<String> VOD_EVENT_TYPES = Set.of("vod_play_ok", "vod_play_error", "vod_play_fallback");
    private static final Logger log = LoggerFactory.getLogger(AdminService.class);

    private final Clock clock;
    private final ObjectMapper objectMapper;
    private final UserRepository userRepository;
    private final InstallRepository installRepository;
    private final UserSyncRepository userSyncRepository;
    private final AuthSessionRepository authSessionRepository;
    private final TelemetryEventRepository telemetryEventRepository;

    public AdminService(
            Clock clock,
            ObjectMapper objectMapper,
            UserRepository userRepository,
            InstallRepository installRepository,
            UserSyncRepository userSyncRepository,
            AuthSessionRepository authSessionRepository,
            TelemetryEventRepository telemetryEventRepository) {
        this.clock = clock;
        this.objectMapper = objectMapper;
        this.userRepository = userRepository;
        this.installRepository = installRepository;
        this.userSyncRepository = userSyncRepository;
        this.authSessionRepository = authSessionRepository;
        this.telemetryEventRepository = telemetryEventRepository;
    }

    @Transactional(readOnly = true)
    public AdminOverviewResponse getOverview(int requestedDays, boolean confirmedOnly) {
        int days = Math.clamp(requestedDays, MIN_DAYS, MAX_DAYS);
        Instant now = clock.instant();
        Instant last24h = now.minus(24, ChronoUnit.HOURS);
        Instant periodStart = now.minus(days, ChronoUnit.DAYS);

        List<TelemetryEvent> periodEvents = confirmedOnly
                ? telemetryEventRepository.findFromConfirmedInstallsSince(periodStart)
                : telemetryEventRepository.findByCreatedAtGreaterThanEqualOrderByCreatedAtAsc(periodStart);
        long totalUsers = userRepository.count();
        long syncedUsers = userSyncRepository.countDistinctUsers();
        long unconfirmedInstalls = installRepository.countByConfirmedAtIsNull();

        Set<String> installs24h = new HashSet<>();
        Map<String, TelemetryDeviceType> latestDeviceByInstall = new HashMap<>();
        Map<String, Set<String>> installsByVersion = new HashMap<>();
        Map<String, VodAccumulator> vodByTarget = new HashMap<>();
        Map<String, TvAccumulator> tvByTarget = new HashMap<>();
        Map<LocalDate, DailyAccumulator> dailyByDate = initDailyBuckets(now, days);

        for (TelemetryEvent event : periodEvents) {
            if (isDebugBuild(event)) {
                continue;
            }

            String installId = event.getInstallId();

            if (!event.getCreatedAt().isBefore(last24h)) {
                installs24h.add(installId);
            }

            latestDeviceByInstall.put(
                    installId,
                    TelemetryDeviceType.fromStoredOrUnknown(event.getDeviceType()));

            String version = normalizeVersion(event.getAppVersion());
            installsByVersion.computeIfAbsent(version, ignored -> new HashSet<>()).add(installId);

            LocalDate eventDate = event.getCreatedAt().atZone(ZoneOffset.UTC).toLocalDate();
            DailyAccumulator daily = dailyByDate.get(eventDate);

            if (daily != null) {
                daily.record(event.getOutcome(), installId);
            }

            recordVodHealth(event, vodByTarget);
            recordTvHealth(event, tvByTarget);
        }

        DeviceBreakdownResponse deviceBreakdown = buildDeviceBreakdown(latestDeviceByInstall);
        List<VersionBreakdownItem> versionBreakdown = buildVersionBreakdown(installsByVersion);
        List<VodHealthItem> vodHealth = buildVodHealth(vodByTarget);
        List<TvHealthItem> tvHealth = buildTvHealth(tvByTarget);
        List<DailyActivityItem> dailyActivity = buildDailyActivity(dailyByDate);

        return new AdminOverviewResponse(
                days,
                installs24h.size(),
                latestDeviceByInstall.size(),
                totalUsers,
                syncedUsers,
                unconfirmedInstalls,
                deviceBreakdown,
                versionBreakdown,
                vodHealth,
                tvHealth,
                dailyActivity);
    }

    @Transactional(readOnly = true)
    public PagedResponse<AdminEventItem> getEvents(
            String eventType,
            String outcome,
            String target,
            String appVersion,
            String deviceType,
            String installId,
            boolean includeDebug,
            int requestedDays,
            int page,
            int size) {
        int days = Math.clamp(requestedDays, MIN_DAYS, MAX_DAYS);
        int clampedPage = Math.max(page, 0);
        int clampedSize = Math.clamp(size, 1, MAX_PAGE_SIZE);
        Instant since = clock.instant().minus(days, ChronoUnit.DAYS);

        Specification<TelemetryEvent> spec = buildEventSpecification(
                since,
                eventType,
                outcome,
                target,
                appVersion,
                deviceType,
                installId,
                includeDebug);
        PageRequest pageable = PageRequest.of(
                clampedPage,
                clampedSize,
                Sort.by(Sort.Order.desc(FIELD_CREATED_AT), Sort.Order.desc(FIELD_ID)));

        Page<TelemetryEvent> resultPage = telemetryEventRepository.findAll(spec, pageable);
        Map<String, Install> installsById = findInstallsOf(resultPage.getContent());
        List<AdminEventItem> items = resultPage.getContent().stream()
                .map(event -> toAdminEventItem(event, installsById.get(event.getInstallId())))
                .toList();

        return PagedResponse.from(resultPage, items);
    }

    @Transactional(readOnly = true)
    public PagedResponse<AdminUserItem> getUsers(int page, int size) {
        int clampedPage = Math.max(page, 0);
        int clampedSize = Math.clamp(size, 1, MAX_PAGE_SIZE);
        PageRequest pageable = PageRequest.of(
                clampedPage,
                clampedSize,
                Sort.by(Sort.Order.desc(FIELD_CREATED_AT), Sort.Order.desc(FIELD_ID)));

        Page<User> userPage = userRepository.findAll(pageable);
        List<User> users = userPage.getContent();

        if (users.isEmpty()) {
            return PagedResponse.from(userPage, List.of());
        }

        List<Long> userIds = users.stream()
                .map(User::getId)
                .toList();
        Instant now = clock.instant();

        Map<Long, UserSyncSummary> syncByUserId = new HashMap<>();

        for (UserSyncSummary summary : userSyncRepository.findSyncSummariesByUserIds(userIds)) {
            syncByUserId.put(summary.getUserId(), summary);
        }

        Map<Long, List<AdminSessionItem>> sessionsByUserId = new HashMap<>();

        for (AuthSession session : authSessionRepository.findActiveByUserIds(userIds, now)) {
            Long ownerId = session.getUser().getId();
            sessionsByUserId.computeIfAbsent(ownerId, ignored -> new ArrayList<>())
                    .add(AdminSessionItem.from(session));
        }

        Map<Long, List<AdminInstallSummary>> installsByUserId = new HashMap<>();

        for (Install install : installRepository.findByUserIdInOrderByLastSeenAtDescIdDesc(userIds)) {
            installsByUserId.computeIfAbsent(install.getUserId(), ignored -> new ArrayList<>())
                    .add(AdminInstallSummary.from(install));
        }

        List<AdminUserItem> items = new ArrayList<>(users.size());

        for (User user : users) {
            UserSyncSummary syncSummary = syncByUserId.get(user.getId());
            Instant lastSyncAt = syncSummary != null ? syncSummary.getLastSyncAt() : null;
            long syncedSectionsCount = syncSummary != null ? syncSummary.getSectionsCount() : 0L;
            List<AdminSessionItem> sessions = sessionsByUserId.getOrDefault(user.getId(), List.of());

            items.add(new AdminUserItem(
                    user.getId(),
                    user.getEmail(),
                    user.getDisplayName(),
                    user.getRole().name(),
                    user.getCreatedAt(),
                    user.getLastSeenAt(),
                    lastSyncAt,
                    syncedSectionsCount,
                    sessions,
                    installsByUserId.getOrDefault(user.getId(), List.of())));
        }

        return PagedResponse.from(userPage, items);
    }

    @Transactional(readOnly = true)
    public PagedResponse<AdminInstallItem> getInstalls(InstallStatus status, int page, int size) {
        int clampedPage = Math.max(page, 0);
        int clampedSize = Math.clamp(size, 1, MAX_PAGE_SIZE);

        Page<Install> installPage = installRepository.findPage(
                status != InstallStatus.CONFIRMED,
                status != InstallStatus.UNCONFIRMED,
                PageRequest.of(clampedPage, clampedSize));
        List<AdminInstallItem> items = installPage.getContent().stream()
                .map(AdminInstallItem::from)
                .toList();

        return PagedResponse.from(installPage, items);
    }

    @Transactional(readOnly = true)
    public AdminInstallDetailResponse getInstall(String installId) {
        return installRepository.findByInstallId(installId)
                .map(this::toInstallDetail)
                .orElseThrow(() -> new InstallNotFoundException(installId));
    }

    @Transactional
    public AdminInstallDetailResponse updateInstall(String installId, AdminInstallUpdateRequest request) {
        Install install = installRepository.findForUpdateByInstallId(installId)
                .orElseThrow(() -> new InstallNotFoundException(installId));

        install.updateLabel(request.label());

        if (request.confirmed()) {
            install.confirm(clock.instant());
        } else {
            install.unconfirm();
        }

        installRepository.save(install);
        log.info("admin_install_updated install_id={} confirmed={}", installId, install.isConfirmed());

        return toInstallDetail(install);
    }

    @Transactional
    public void approveUser(Long userId) {
        // The lock keeps a sync write that runs at the same time from putting the old role back.
        User user = userRepository.findForUpdateById(userId)
                .orElseThrow(UserNotFoundException::new);

        if (user.getRole() == UserRole.PENDING) {
            user.approve();
            userRepository.save(user);
            log.info("admin_user_approved user_id={}", userId);
        }
    }

    @Transactional
    public void revokeSession(Long sessionId) {
        AuthSession session = authSessionRepository.findById(sessionId)
                .orElseThrow(() -> new AuthSessionNotFoundException(sessionId));

        if (!session.isRevoked()) {
            session.revoke(clock.instant());
            authSessionRepository.save(session);
            log.info("admin_session_revoked session_id={}", sessionId);
        }
    }

    private Specification<TelemetryEvent> buildEventSpecification(
            Instant since,
            String eventType,
            String outcome,
            String target,
            String appVersion,
            String deviceType,
            String installId,
            boolean includeDebug) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.greaterThanOrEqualTo(root.get(FIELD_CREATED_AT), since));

            if (hasText(eventType)) {
                predicates.add(cb.equal(root.get(FIELD_EVENT_TYPE), eventType.trim()));
            }

            if (hasText(outcome)) {
                predicates.add(cb.equal(
                        root.get(FIELD_OUTCOME),
                        outcome.trim().toLowerCase(Locale.ROOT)));
            }

            if (hasText(target)) {
                String pattern = "%" + escapeLike(target.trim().toLowerCase(Locale.ROOT)) + "%";
                predicates.add(cb.like(cb.lower(root.get(FIELD_TARGET)), pattern, LIKE_ESCAPE_CHAR));
            }

            if (hasText(appVersion)) {
                predicates.add(cb.equal(root.get(FIELD_APP_VERSION), appVersion.trim()));
            }

            if (hasText(deviceType)) {
                predicates.add(cb.equal(
                        root.get(FIELD_DEVICE_TYPE),
                        deviceType.trim().toLowerCase(Locale.ROOT)));
            }

            if (hasText(installId)) {
                predicates.add(cb.equal(root.get(FIELD_INSTALL_ID), installId.trim()));
            }

            // Asking for one install or version is explicit enough to show its debug events.
            if (!includeDebug && !hasText(installId) && !hasText(appVersion)) {
                predicates.add(cb.or(
                        cb.isNull(root.get(FIELD_APP_VERSION)),
                        cb.notLike(root.get(FIELD_APP_VERSION), "%" + DEBUG_VERSION_SUFFIX)));
            }

            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private Map<LocalDate, DailyAccumulator> initDailyBuckets(Instant now, int days) {
        LocalDate today = now.atZone(ZoneOffset.UTC).toLocalDate();
        LocalDate startDate = today.minusDays(days - 1L);
        Map<LocalDate, DailyAccumulator> buckets = new LinkedHashMap<>();

        for (LocalDate date = startDate; !date.isAfter(today); date = date.plusDays(1)) {
            buckets.put(date, new DailyAccumulator());
        }

        return buckets;
    }

    private void recordVodHealth(TelemetryEvent event, Map<String, VodAccumulator> vodByTarget) {
        if (!VOD_EVENT_TYPES.contains(event.getEventType()) || !hasText(event.getTarget())) {
            return;
        }

        VodAccumulator accumulator = vodByTarget.computeIfAbsent(
                event.getTarget(),
                ignored -> new VodAccumulator());
        accumulator.record(event.getOutcome());
    }

    private void recordTvHealth(TelemetryEvent event, Map<String, TvAccumulator> tvByTarget) {
        if (!TV_EVENT_TYPES.contains(event.getEventType()) || !hasText(event.getTarget())) {
            return;
        }

        TvAccumulator accumulator = tvByTarget.computeIfAbsent(
                event.getTarget(),
                ignored -> new TvAccumulator());
        String channelName = extractChannelName(event.getMeta());
        accumulator.record(event.getOutcome(), channelName);
    }

    private DeviceBreakdownResponse buildDeviceBreakdown(
            Map<String, TelemetryDeviceType> latestDeviceByInstall) {
        long tv = 0;
        long phone = 0;
        long unknown = 0;

        for (TelemetryDeviceType deviceType : latestDeviceByInstall.values()) {
            switch (deviceType) {
                case TV -> tv++;
                case PHONE -> phone++;
                case UNKNOWN -> unknown++;
            }
        }

        return new DeviceBreakdownResponse(tv, phone, unknown);
    }

    private List<VersionBreakdownItem> buildVersionBreakdown(
            Map<String, Set<String>> installsByVersion) {
        return installsByVersion.entrySet().stream()
                .map(entry -> new VersionBreakdownItem(entry.getKey(), entry.getValue().size()))
                .sorted(Comparator.comparingLong(VersionBreakdownItem::installs).reversed()
                        .thenComparing(VersionBreakdownItem::appVersion))
                .toList();
    }

    private List<VodHealthItem> buildVodHealth(Map<String, VodAccumulator> vodByTarget) {
        List<VodHealthItem> items = new ArrayList<>();

        for (Map.Entry<String, VodAccumulator> entry : vodByTarget.entrySet()) {
            VodAccumulator stats = entry.getValue();
            long total = stats.total();

            if (total == 0) {
                continue;
            }

            items.add(new VodHealthItem(
                    entry.getKey(),
                    stats.ok,
                    stats.error,
                    stats.fallback,
                    total,
                    roundPercentage(stats.ok, total)));
        }

        items.sort(Comparator.comparingLong(VodHealthItem::total).reversed()
                .thenComparing(VodHealthItem::target));

        return items;
    }

    private List<TvHealthItem> buildTvHealth(Map<String, TvAccumulator> tvByTarget) {
        List<TvHealthItem> items = new ArrayList<>();

        for (Map.Entry<String, TvAccumulator> entry : tvByTarget.entrySet()) {
            TvAccumulator stats = entry.getValue();
            long total = stats.total();

            if (total == 0) {
                continue;
            }

            items.add(new TvHealthItem(
                    entry.getKey(),
                    stats.channelName,
                    stats.ok,
                    stats.error,
                    total,
                    roundPercentage(stats.ok, total)));
        }

        items.sort(Comparator.comparingLong(TvHealthItem::error).reversed()
                .thenComparing(Comparator.comparingLong(TvHealthItem::total).reversed())
                .thenComparing(TvHealthItem::target));

        if (items.size() > MAX_TV_HEALTH_ITEMS) {
            return items.subList(0, MAX_TV_HEALTH_ITEMS);
        }

        return items;
    }

    private List<DailyActivityItem> buildDailyActivity(Map<LocalDate, DailyAccumulator> dailyByDate) {
        List<DailyActivityItem> items = new ArrayList<>(dailyByDate.size());

        for (Map.Entry<LocalDate, DailyAccumulator> entry : dailyByDate.entrySet()) {
            DailyAccumulator bucket = entry.getValue();
            items.add(new DailyActivityItem(
                    entry.getKey().toString(),
                    bucket.totalEvents,
                    bucket.errors,
                    bucket.installs.size()));
        }

        return items;
    }

    private AdminInstallDetailResponse toInstallDetail(Install install) {
        String userEmail = install.getUserId() == null
                ? null
                : userRepository.findById(install.getUserId()).map(User::getEmail).orElse(null);
        List<Install> sameDevice = install.getAndroidId() == null
                ? List.of()
                : installRepository.findByAndroidIdAndInstallIdNotOrderByLastSeenAtDescIdDesc(
                        install.getAndroidId(),
                        install.getInstallId());

        return new AdminInstallDetailResponse(
                AdminInstallItem.from(install),
                install.getDeviceName(),
                install.getAndroidId(),
                install.getLastIp(),
                userEmail,
                parseMeta(install.getInfo()),
                sameDevice.stream().map(AdminInstallSummary::from).toList());
    }

    private Map<String, Install> findInstallsOf(List<TelemetryEvent> events) {
        Set<String> installIds = events.stream()
                .map(TelemetryEvent::getInstallId)
                .collect(Collectors.toSet());

        return installRepository.findByInstallIdIn(installIds).stream()
                .collect(Collectors.toMap(Install::getInstallId, Function.identity()));
    }

    private AdminEventItem toAdminEventItem(TelemetryEvent event, Install install) {
        return new AdminEventItem(
                event.getId(),
                event.getCreatedAt(),
                event.getEventType(),
                event.getOutcome(),
                event.getTarget(),
                event.getAppVersion(),
                event.getDeviceType(),
                event.getInstallId(),
                install != null ? install.displayName() : null,
                install != null && install.isConfirmed(),
                event.getUserId(),
                parseMeta(event.getMeta()));
    }

    private JsonNode parseMeta(String rawMeta) {
        if (!hasText(rawMeta)) {
            return null;
        }

        try {
            return objectMapper.readTree(rawMeta);
        } catch (JsonProcessingException ex) {
            log.warn("telemetry_meta_parse_failed reason={}", ex.getMessage());
            return null;
        }
    }

    private String extractChannelName(String rawMeta) {
        JsonNode node = parseMeta(rawMeta);

        if (node == null || !node.isObject()) {
            return null;
        }

        String channelName = readTextField(node, META_FIELD_CHANNEL_NAME);

        if (channelName != null) {
            return channelName;
        }

        return readTextField(node, META_FIELD_NAME);
    }

    private String readTextField(JsonNode node, String fieldName) {
        JsonNode field = node.get(fieldName);

        if (field == null || !field.isTextual()) {
            return null;
        }

        String text = field.asText().trim();
        return text.isEmpty() ? null : text;
    }

    private boolean isDebugBuild(TelemetryEvent event) {
        return normalizeVersion(event.getAppVersion()).endsWith(DEBUG_VERSION_SUFFIX);
    }

    private String normalizeVersion(String appVersion) {
        if (!hasText(appVersion)) {
            return UNKNOWN_VERSION;
        }

        return appVersion.trim();
    }

    private double roundPercentage(long numerator, long denominator) {
        if (denominator <= 0) {
            return 0.0;
        }

        return Math.round((numerator * 10000.0) / denominator) / 100.0;
    }

    private String escapeLike(String value) {
        return value
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private static final class VodAccumulator {

        private long ok;
        private long error;
        private long fallback;

        private void record(String outcome) {
            if (TelemetryOutcome.OK.value().equals(outcome)) {
                ok++;
            } else if (TelemetryOutcome.ERROR.value().equals(outcome)) {
                error++;
            } else if (TelemetryOutcome.FALLBACK.value().equals(outcome)) {
                fallback++;
            }
        }

        private long total() {
            return ok + error + fallback;
        }
    }

    private static final class TvAccumulator {

        private long ok;
        private long error;
        private String channelName;

        private void record(String outcome, String latestChannelName) {
            if (TelemetryOutcome.OK.value().equals(outcome)) {
                ok++;
            } else if (TelemetryOutcome.ERROR.value().equals(outcome)) {
                error++;
            }

            if (latestChannelName != null) {
                channelName = latestChannelName;
            }
        }

        private long total() {
            return ok + error;
        }
    }

    private static final class DailyAccumulator {

        private long errors;
        private long totalEvents;
        private final Set<String> installs = new HashSet<>();

        private void record(String outcome, String installId) {
            totalEvents++;
            installs.add(installId);

            if (TelemetryOutcome.ERROR.value().equals(outcome)) {
                errors++;
            }
        }
    }
}
