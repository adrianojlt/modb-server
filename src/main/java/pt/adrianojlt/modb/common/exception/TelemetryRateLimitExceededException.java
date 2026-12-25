package pt.adrianojlt.modb.common.exception;

public class TelemetryRateLimitExceededException extends RuntimeException {

    public TelemetryRateLimitExceededException() {
        super("Telemetry rate limit exceeded");
    }
}
