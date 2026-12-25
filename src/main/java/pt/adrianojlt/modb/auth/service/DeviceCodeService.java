package pt.adrianojlt.modb.auth.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pt.adrianojlt.modb.auth.dto.AuthResponse;
import pt.adrianojlt.modb.auth.dto.DeviceApproveResponse;
import pt.adrianojlt.modb.auth.dto.DeviceCodeRequest;
import pt.adrianojlt.modb.auth.dto.DeviceCodeResponse;
import pt.adrianojlt.modb.auth.dto.DevicePollResponse;
import pt.adrianojlt.modb.auth.entity.DeviceCode;
import pt.adrianojlt.modb.auth.entity.DeviceCodeStatus;
import pt.adrianojlt.modb.auth.entity.User;
import pt.adrianojlt.modb.auth.repository.DeviceCodeRepository;
import pt.adrianojlt.modb.auth.repository.UserRepository;
import pt.adrianojlt.modb.auth.security.OpaqueTokenService;
import pt.adrianojlt.modb.common.exception.DeviceCodeNotFoundException;
import pt.adrianojlt.modb.common.exception.InvalidDeviceCodeException;
import pt.adrianojlt.modb.common.exception.UserNotFoundException;

@Service
public class DeviceCodeService {

    private static final int POLL_INTERVAL_SECONDS = 5;
    private static final int MAX_GENERATION_ATTEMPTS = 10;
    private static final String LINK_PATH = "/link";
    private static final Duration DEVICE_CODE_TTL = Duration.ofMinutes(10);
    private static final Pattern COMPACT_USER_CODE_PATTERN = Pattern.compile("^[A-Z0-9]{6}$");
    private static final Logger log = LoggerFactory.getLogger(DeviceCodeService.class);

    private final Clock clock;
    private final String verificationUrl;
    private final UserRepository userRepository;
    private final AuthSessionService authSessionService;
    private final OpaqueTokenService opaqueTokenService;
    private final DeviceCodeRepository deviceCodeRepository;

    public DeviceCodeService(
            Clock clock,
            UserRepository userRepository,
            AuthSessionService authSessionService,
            OpaqueTokenService opaqueTokenService,
            DeviceCodeRepository deviceCodeRepository,
            @Value("${app.public-base-url}") String publicBaseUrl) {
        this.clock = clock;
        this.userRepository = userRepository;
        this.authSessionService = authSessionService;
        this.opaqueTokenService = opaqueTokenService;
        this.deviceCodeRepository = deviceCodeRepository;
        this.verificationUrl = stripTrailingSlash(publicBaseUrl) + LINK_PATH;
    }

    @Transactional
    public DeviceCodeResponse startDeviceFlow(DeviceCodeRequest request) {
        Instant now = clock.instant();
        String userCode = generateUniqueUserCode();
        String rawDeviceCode = opaqueTokenService.generateOpaqueToken();
        String deviceCodeHash = opaqueTokenService.sha256Hex(rawDeviceCode);
        String deviceType = request != null ? normalizeOptional(request.deviceType()) : null;
        String deviceName = request != null ? normalizeOptional(request.deviceName()) : null;

        DeviceCode entity = new DeviceCode(
                userCode,
                deviceCodeHash,
                deviceType,
                deviceName,
                now,
                now.plus(DEVICE_CODE_TTL));
        deviceCodeRepository.save(entity);
        log.info("device_code_created device_type={}", deviceType);

        return new DeviceCodeResponse(
                rawDeviceCode,
                userCode,
                verificationUrl,
                DEVICE_CODE_TTL.toSeconds(),
                POLL_INTERVAL_SECONDS);
    }

    @Transactional(noRollbackFor = InvalidDeviceCodeException.class)
    public DeviceApproveResponse approveDeviceCode(Long userId, String rawUserCode) {
        String normalizedCode = normalizeUserCode(rawUserCode);
        DeviceCode deviceCode = deviceCodeRepository.findByUserCode(normalizedCode)
                .orElseThrow(DeviceCodeNotFoundException::new);

        Instant now = clock.instant();

        if (deviceCode.isExpired(now)) {
            if (deviceCode.getStatus() == DeviceCodeStatus.PENDING) {
                deviceCode.markExpired();
                deviceCodeRepository.save(deviceCode);
            }

            throw new InvalidDeviceCodeException("Device code has expired");
        }

        if (deviceCode.getStatus() != DeviceCodeStatus.PENDING) {
            throw new InvalidDeviceCodeException("Device code has already been used");
        }

        User approvingUser = userRepository.findById(userId)
                .orElseThrow(UserNotFoundException::new);

        deviceCode.approve(approvingUser);
        deviceCodeRepository.save(deviceCode);
        log.info("device_code_approved user_id={} device_code_id={}", userId, deviceCode.getId());

        return new DeviceApproveResponse(
                DeviceCodeStatus.APPROVED.apiValue(),
                deviceCode.getDeviceType(),
                deviceCode.getDeviceName());
    }

    @Transactional
    public DevicePollResponse pollDeviceCode(String rawDeviceCode) {
        Instant now = clock.instant();
        String deviceCodeHash = opaqueTokenService.sha256Hex(rawDeviceCode.trim());
        Optional<DeviceCode> maybeDeviceCode = deviceCodeRepository.findByDeviceCodeHash(deviceCodeHash);

        if (maybeDeviceCode.isEmpty()) {
            return DevicePollResponse.expired();
        }

        DeviceCode deviceCode = maybeDeviceCode.get();

        if (deviceCode.getStatus() == DeviceCodeStatus.CONSUMED
                || deviceCode.getStatus() == DeviceCodeStatus.EXPIRED) {
            return DevicePollResponse.expired();
        }

        if (deviceCode.isExpired(now)) {
            deviceCode.markExpired();
            deviceCodeRepository.save(deviceCode);

            return DevicePollResponse.expired();
        }

        if (deviceCode.getStatus() == DeviceCodeStatus.PENDING) {
            return DevicePollResponse.pending();
        }

        User approvedUser = deviceCode.getUser();

        if (approvedUser == null) {
            return DevicePollResponse.expired();
        }

        deviceCode.markConsumed();
        deviceCodeRepository.save(deviceCode);
        log.info("device_code_consumed user_id={} device_code_id={}", approvedUser.getId(), deviceCode.getId());

        AuthResponse auth = authSessionService.createSession(
                approvedUser,
                deviceCode.getDeviceType(),
                deviceCode.getDeviceName());

        return DevicePollResponse.approved(auth);
    }

    private String generateUniqueUserCode() {
        for (int attempt = 0; attempt < MAX_GENERATION_ATTEMPTS; attempt++) {
            String candidate = opaqueTokenService.generateUserCode();

            if (!deviceCodeRepository.existsByUserCode(candidate)) {
                return candidate;
            }
        }

        throw new IllegalStateException("Failed to generate unique device user code");
    }

    private String normalizeUserCode(String rawUserCode) {
        String compact = rawUserCode.trim()
                .toUpperCase(Locale.ROOT)
                .replaceAll("[\\s-]+", "");

        if (!COMPACT_USER_CODE_PATTERN.matcher(compact).matches()) {
            throw new InvalidDeviceCodeException("Invalid device code format");
        }

        return compact.substring(0, 3) + "-" + compact.substring(3);
    }

    private String stripTrailingSlash(String url) {
        String trimmed = url.trim();

        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }

        return trimmed;
    }

    private String normalizeOptional(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }

        return value.trim();
    }
}
