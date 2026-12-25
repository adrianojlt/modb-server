package pt.adrianojlt.modb.telemetry.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class TelemetryRateLimiter {

    private static final int PRUNE_THRESHOLD = 1024;
    private static final String IP_PREFIX = "ip:";
    private static final String INSTALL_PREFIX = "install:";
    private static final Duration WINDOW = Duration.ofMinutes(1);

    private final Clock clock;
    private final int maxEventsPerMinute;
    private final Map<String, Bucket> buckets;

    public TelemetryRateLimiter(
            Clock clock,
            @Value("${app.telemetry.rate-limit-per-minute:120}") int maxEventsPerMinute) {
        this.clock = clock;
        this.buckets = new HashMap<>();
        this.maxEventsPerMinute = maxEventsPerMinute;
    }

    public synchronized boolean tryAcquire(String clientIp, Map<String, Integer> eventsPerInstall) {
        Instant now = clock.instant();
        Instant cutoff = now.minus(WINDOW);
        int totalEvents = 0;

        for (int count : eventsPerInstall.values()) {
            totalEvents += count;
        }

        if (totalEvents <= 0) {
            return true;
        }

        String ipKey = IP_PREFIX + clientIp;
        Bucket ipBucket = buckets.get(ipKey);

        if (ipBucket != null) {
            ipBucket.evictExpired(cutoff);

            if (ipBucket.totalCount + totalEvents > maxEventsPerMinute) {
                return false;
            }
        } else if (totalEvents > maxEventsPerMinute) {
            return false;
        }

        for (Map.Entry<String, Integer> entry : eventsPerInstall.entrySet()) {
            String installKey = INSTALL_PREFIX + entry.getKey();
            int requested = entry.getValue();
            Bucket installBucket = buckets.get(installKey);

            if (installBucket != null) {
                installBucket.evictExpired(cutoff);

                if (installBucket.totalCount + requested > maxEventsPerMinute) {
                    return false;
                }
            } else if (requested > maxEventsPerMinute) {
                return false;
            }
        }

        record(ipKey, now, totalEvents);

        for (Map.Entry<String, Integer> entry : eventsPerInstall.entrySet()) {
            record(INSTALL_PREFIX + entry.getKey(), now, entry.getValue());
        }

        if (buckets.size() > PRUNE_THRESHOLD) {
            pruneStaleBuckets(cutoff);
        }

        return true;
    }

    public synchronized void reset() {
        buckets.clear();
    }

    private void record(String key, Instant now, int count) {
        Bucket bucket = buckets.computeIfAbsent(key, ignored -> new Bucket());
        bucket.add(now, count);
    }

    private void pruneStaleBuckets(Instant cutoff) {
        Iterator<Map.Entry<String, Bucket>> iterator = buckets.entrySet().iterator();

        while (iterator.hasNext()) {
            Bucket bucket = iterator.next().getValue();
            bucket.evictExpired(cutoff);

            if (bucket.totalCount == 0) {
                iterator.remove();
            }
        }
    }

    private record Entry(Instant timestamp, int count) {
    }

    private static final class Bucket {

        private final Deque<Entry> entries = new ArrayDeque<>();
        private int totalCount;

        private void evictExpired(Instant cutoff) {
            while (!entries.isEmpty() && !entries.peekFirst().timestamp().isAfter(cutoff)) {
                Entry expired = entries.removeFirst();
                totalCount -= expired.count();
            }
        }

        private void add(Instant timestamp, int count) {
            entries.addLast(new Entry(timestamp, count));
            totalCount += count;
        }
    }
}
