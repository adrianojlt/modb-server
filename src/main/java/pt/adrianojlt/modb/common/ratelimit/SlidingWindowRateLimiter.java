package pt.adrianojlt.modb.common.ratelimit;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/** In-memory limit per key over the last minute. */
public class SlidingWindowRateLimiter {

    private static final int PRUNE_THRESHOLD = 1024;
    private static final Duration WINDOW = Duration.ofMinutes(1);

    private final Clock clock;
    private final int maxPerMinute;
    private final Map<String, Bucket> buckets;

    public SlidingWindowRateLimiter(Clock clock, int maxPerMinute) {
        this.clock = clock;
        this.buckets = new HashMap<>();
        this.maxPerMinute = maxPerMinute;
    }

    /** Takes the requested count from every key, or from none when one of them would go over the limit. */
    public synchronized boolean tryAcquire(Map<String, Integer> requestedByKey) {
        Instant now = clock.instant();
        Instant cutoff = now.minus(WINDOW);

        for (Map.Entry<String, Integer> entry : requestedByKey.entrySet()) {
            int requested = entry.getValue();
            Bucket bucket = buckets.get(entry.getKey());

            if (bucket != null) {
                bucket.evictExpired(cutoff);

                if (bucket.totalCount + requested > maxPerMinute) {
                    return false;
                }
            } else if (requested > maxPerMinute) {
                return false;
            }
        }

        for (Map.Entry<String, Integer> entry : requestedByKey.entrySet()) {
            record(entry.getKey(), now, entry.getValue());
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
