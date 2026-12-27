package pt.adrianojlt.modb.telemetry.service;

import java.time.Clock;
import java.util.HashMap;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import pt.adrianojlt.modb.common.ratelimit.SlidingWindowRateLimiter;

@Component
public class TelemetryRateLimiter {

    private static final String IP_PREFIX = "ip:";
    private static final String INSTALL_PREFIX = "install:";

    private final SlidingWindowRateLimiter rateLimiter;

    public TelemetryRateLimiter(
            Clock clock,
            @Value("${app.telemetry.rate-limit-per-minute:120}") int maxEventsPerMinute) {
        this.rateLimiter = new SlidingWindowRateLimiter(clock, maxEventsPerMinute);
    }

    public boolean tryAcquire(String clientIp, Map<String, Integer> eventsPerInstall) {
        Map<String, Integer> eventsPerKey = new HashMap<>();
        int totalEvents = 0;

        for (Map.Entry<String, Integer> entry : eventsPerInstall.entrySet()) {
            eventsPerKey.put(INSTALL_PREFIX + entry.getKey(), entry.getValue());
            totalEvents += entry.getValue();
        }

        if (totalEvents <= 0) {
            return true;
        }

        eventsPerKey.put(IP_PREFIX + clientIp, totalEvents);

        return rateLimiter.tryAcquire(eventsPerKey);
    }

    public void reset() {
        rateLimiter.reset();
    }
}
