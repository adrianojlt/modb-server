package pt.adrianojlt.modb.telemetry.entity;

import java.util.Arrays;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import pt.adrianojlt.modb.common.exception.InvalidTelemetryEventException;

public enum TelemetryOutcome {
    OK("ok"),
    ERROR("error"),
    FALLBACK("fallback"),
    INFO("info");

    private static final Map<String, TelemetryOutcome> BY_VALUE = Arrays.stream(values())
            .collect(Collectors.toUnmodifiableMap(TelemetryOutcome::value, Function.identity()));

    private final String value;

    TelemetryOutcome(String value) {
        this.value = value;
    }

    public String value() {
        return value;
    }

    public static TelemetryOutcome fromValue(String rawValue) {
        if (rawValue == null || rawValue.isBlank()) {
            throw new InvalidTelemetryEventException("Telemetry outcome must not be blank");
        }

        TelemetryOutcome outcome = BY_VALUE.get(rawValue.trim());

        if (outcome == null) {
            throw new InvalidTelemetryEventException("Invalid telemetry outcome: " + rawValue);
        }

        return outcome;
    }
}
