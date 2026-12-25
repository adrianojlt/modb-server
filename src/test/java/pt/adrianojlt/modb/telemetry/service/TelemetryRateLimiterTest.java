package pt.adrianojlt.modb.telemetry.service;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TelemetryRateLimiterTest {

    @Test
    void enforcesPerIpAndPerInstallLimitsAndResetsAfterWindow() {
        MutableClock clock = new MutableClock(Instant.parse("2026-12-25T12:00:00Z"));
        TelemetryRateLimiter limiter = new TelemetryRateLimiter(clock, 5);

        assertThat(limiter.tryAcquire("10.0.0.1", Map.of("install-a", 3))).isTrue();
        assertThat(limiter.tryAcquire("10.0.0.1", Map.of("install-b", 3))).isFalse();
        assertThat(limiter.tryAcquire("10.0.0.2", Map.of("install-a", 3))).isFalse();
        assertThat(limiter.tryAcquire("10.0.0.2", Map.of("install-a", 2))).isTrue();
        assertThat(limiter.tryAcquire("10.0.0.1", Map.of("install-b", 2))).isTrue();

        clock.advanceSeconds(61);

        assertThat(limiter.tryAcquire("10.0.0.1", Map.of("install-a", 5))).isTrue();
    }

    @Test
    void rejectsAtomicallyWithoutConsumingQuotaFromOtherKeys() {
        MutableClock clock = new MutableClock(Instant.parse("2026-12-25T12:00:00Z"));
        TelemetryRateLimiter limiter = new TelemetryRateLimiter(clock, 4);

        assertThat(limiter.tryAcquire("10.0.0.1", Map.of("install-a", 3))).isTrue();
        assertThat(limiter.tryAcquire("10.0.0.2", Map.of("install-b", 2, "install-a", 2))).isFalse();
        assertThat(limiter.tryAcquire("10.0.0.2", Map.of("install-b", 4))).isTrue();
    }

    private static final class MutableClock extends Clock {

        private Instant current;

        private MutableClock(Instant initial) {
            this.current = initial;
        }

        private void advanceSeconds(long seconds) {
            this.current = this.current.plusSeconds(seconds);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return current;
        }
    }
}
