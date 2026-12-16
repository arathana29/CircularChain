package com.circularchain.service;

import com.circularchain.exception.ApiException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Small in-process sliding-window rate limiter.
 *
 * <p>Deliberately not Redis: one backend process is the current deployment
 * unit. If more than one backend instance is ever started, this must move to a
 * shared store. The design is a single class so the change stays local.</p>
 *
 * <p>Limits are per key (for example "login:1.2.3.4"). The window holds only
 * timestamps, so memory per key is tiny and the sweep removes idle keys.</p>
 */
@Service
public class RateLimitService {

    private final Map<String, Deque<Instant>> hits = new ConcurrentHashMap<>();
    private final Map<String, Instant> lastTouch = new ConcurrentHashMap<>();

    /**
     * @throws ApiException 429 when the key has used its allowance in the window
     */
    public void check(String key, int limit, int windowSeconds) {
        if (limit <= 0) {
            return;
        }
        Instant now = Instant.now();
        Instant windowStart = now.minusSeconds(Math.max(1, windowSeconds));
        Deque<Instant> queue = hits.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (queue) {
            while (!queue.isEmpty() && queue.peekFirst().isBefore(windowStart)) {
                queue.pollFirst();
            }
            if (queue.size() >= limit) {
                throw ApiException.tooManyRequests(
                        "Too many attempts. Please wait a minute and try again.");
            }
            queue.addLast(now);
        }
        lastTouch.put(key, now);
    }

    /** Empties the bucket for a key after a successful login, so a real user is not punished. */
    public void clear(String key) {
        hits.remove(key);
        lastTouch.remove(key);
    }

    @Scheduled(fixedDelay = 300_000L)
    public void sweep() {
        Instant cutoff = Instant.now().minusSeconds(3600);
        lastTouch.entrySet().removeIf(entry -> {
            if (entry.getValue().isBefore(cutoff)) {
                hits.remove(entry.getKey());
                return true;
            }
            return false;
        });
    }
}
