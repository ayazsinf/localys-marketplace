package com.localys.marketplace.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Counts actions per key over a sliding window, to stop spam bots and brute force.
 *
 * <p>Kept in memory, so the limits are per backend instance and reset on restart: enough for a
 * single instance. Moving to several instances means moving this to Redis.
 */
@Service
public class RateLimitService {

    private final Map<String, Deque<Long>> hits = new ConcurrentHashMap<>();
    private final Clock clock;
    private final boolean enabled;
    /** The longest window in use, so cleanup never drops hits that still count. */
    private volatile long longestWindowMillis = Duration.ofHours(1).toMillis();

    @Autowired
    public RateLimitService(@Value("${app.rate-limit.enabled:true}") boolean enabled) {
        this(enabled, Clock.systemUTC());
    }

    RateLimitService(boolean enabled, Clock clock) {
        this.enabled = enabled;
        this.clock = clock;
    }

    /**
     * Records one action under {@code key} and tells whether it is allowed. A refused action is
     * not counted, so a client that waits gets through as soon as older actions leave the window.
     *
     * @return 0 when allowed, otherwise the seconds to wait before trying again
     */
    public long tryAcquire(String key, int limit, Duration window) {
        if (!enabled) {
            return 0;
        }
        long windowMillis = window.toMillis();
        if (windowMillis > longestWindowMillis) {
            longestWindowMillis = windowMillis;
        }
        long now = clock.millis();
        Deque<Long> times = hits.computeIfAbsent(key, ignored -> new ArrayDeque<>());
        synchronized (times) {
            while (!times.isEmpty() && times.peekFirst() <= now - windowMillis) {
                times.pollFirst();
            }
            if (times.size() >= limit) {
                long retryMillis = times.peekFirst() + windowMillis - now;
                return Math.max(1, (retryMillis + 999) / 1000);
            }
            times.addLast(now);
            return 0;
        }
    }

    /** Drops keys with no recent hits so the map does not grow forever. */
    @Scheduled(fixedDelay = 600_000)
    public void cleanup() {
        long cutoff = clock.millis() - longestWindowMillis;
        hits.entrySet().removeIf(entry -> {
            Deque<Long> times = entry.getValue();
            synchronized (times) {
                return times.isEmpty() || times.peekLast() <= cutoff;
            }
        });
    }

    int trackedKeys() {
        return hits.size();
    }
}
