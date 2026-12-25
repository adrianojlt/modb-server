package pt.adrianojlt.modb.telemetry.entity;

import java.util.Arrays;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import pt.adrianojlt.modb.common.exception.InvalidTelemetryEventException;

public enum TelemetryDeviceType {
    TV("tv"),
    PHONE("phone"),
    UNKNOWN("unknown");

    private static final Map<String, TelemetryDeviceType> BY_VALUE = Arrays.stream(values())
            .collect(Collectors.toUnmodifiableMap(TelemetryDeviceType::value, Function.identity()));

    private final String value;

    TelemetryDeviceType(String value) {
        this.value = value;
    }

    public String value() {
        return value;
    }

    public static TelemetryDeviceType fromValue(String rawValue) {
        if (rawValue == null || rawValue.isBlank()) {
            throw new InvalidTelemetryEventException("Telemetry deviceType must not be blank");
        }

        TelemetryDeviceType deviceType = BY_VALUE.get(rawValue.trim());

        if (deviceType == null) {
            throw new InvalidTelemetryEventException("Invalid telemetry deviceType: " + rawValue);
        }

        return deviceType;
    }

    public static TelemetryDeviceType fromStoredOrUnknown(String rawValue) {
        if (rawValue == null || rawValue.isBlank()) {
            return UNKNOWN;
        }

        return BY_VALUE.getOrDefault(rawValue.trim(), UNKNOWN);
    }
}
