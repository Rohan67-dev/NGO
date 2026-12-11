package com.ngo.impact.security;

import com.ngo.impact.exception.TooManyRequestsException;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Sliding-window rate limiter for admin login attempts (max 5 failures per 15-minute window per key).
 */
@Component
public class LoginRateLimiter {

    private static final int MAX_FAILED_ATTEMPTS = 5;
    private static final long WINDOW_SECONDS = 15 * 60L;

    private static final class AttemptWindow {
        int failedCount;
        long windowStartEpochSeconds;
    }

    private final Map<String, AttemptWindow> attempts = new ConcurrentHashMap<>();

    public void checkAllowed(String key) {
        AttemptWindow window = attempts.get(key);
        if (window == null) return;
        long now = Instant.now().getEpochSecond();
        synchronized (window) {
            if (now - window.windowStartEpochSeconds >= WINDOW_SECONDS) {
                attempts.remove(key);
                return;
            }
            if (window.failedCount >= MAX_FAILED_ATTEMPTS) {
                long remainingMin = Math.max(1, (WINDOW_SECONDS - (now - window.windowStartEpochSeconds) + 59) / 60);
                throw new TooManyRequestsException(
                        "Too many failed administrator login attempts. Please wait " + remainingMin + " minute(s) and try again.");
            }
        }
    }

    public void recordFailure(String key) {
        long now = Instant.now().getEpochSecond();
        AttemptWindow window = attempts.computeIfAbsent(key, k -> {
            AttemptWindow w = new AttemptWindow();
            w.windowStartEpochSeconds = now;
            return w;
        });
        synchronized (window) {
            if (now - window.windowStartEpochSeconds >= WINDOW_SECONDS) {
                window.failedCount = 1;
                window.windowStartEpochSeconds = now;
            } else {
                window.failedCount++;
            }
        }
    }

    public void reset(String key) {
        attempts.remove(key);
    }

    public void clearAll() {
        attempts.clear();
    }
}
