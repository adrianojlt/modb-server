package pt.adrianojlt.modb.telemetry.entity;

import java.util.Arrays;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import pt.adrianojlt.modb.common.exception.InvalidTelemetryEventException;

public enum TelemetryEventType {
    APP_OPEN("app_open"),
    INSTALL_INFO("install_info"),
    VOD_PLAY_OK("vod_play_ok"),
    VOD_PLAY_ERROR("vod_play_error"),
    TV_PLAY_OK("tv_play_ok"),
    TV_PLAY_ERROR("tv_play_error");

    private static final Map<String, TelemetryEventType> BY_VALUE = Arrays.stream(values())
            .collect(Collectors.toUnmodifiableMap(TelemetryEventType::value, Function.identity()));

    private final String value;

    TelemetryEventType(String value) {
        this.value = value;
    }

    public String value() {
        return value;
    }

    public static TelemetryEventType fromValue(String rawValue) {
        if (rawValue == null || rawValue.isBlank()) {
            throw new InvalidTelemetryEventException("Telemetry eventType must not be blank");
        }

        TelemetryEventType eventType = BY_VALUE.get(rawValue.trim());

        if (eventType == null) {
            throw new InvalidTelemetryEventException("Invalid telemetry eventType: " + rawValue);
        }

        return eventType;
    }
}
