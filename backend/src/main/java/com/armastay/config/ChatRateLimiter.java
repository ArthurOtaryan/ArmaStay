package com.armastay.config;

import org.springframework.stereotype.Component;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class ChatRateLimiter {

    private static final long MINUTE_MS = 60_000L;
    private static final long HOUR_MS = 3_600_000L;

    private final ConcurrentHashMap<String, Deque<Long>> timestampsByKey = new ConcurrentHashMap<>();

    public RateLimitDecision tryAcquire(String key, ChatRateLimitProperties properties) {
        if (key == null || key.isBlank() || properties == null || !properties.isMessageRateLimitEnabled()) {
            return RateLimitDecision.allowed();
        }

        long now = System.currentTimeMillis();
        Deque<Long> timestamps = timestampsByKey.computeIfAbsent(key, ignored -> new ArrayDeque<>());

        synchronized (timestamps) {
            prune(timestamps, now - HOUR_MS);
            if (timestampsByKey.size() > 2000) {
                timestampsByKey.entrySet().removeIf(entry -> {
                    if (entry.getValue() == timestamps) {
                        return false;
                    }
                    Deque<Long> other = entry.getValue();
                    synchronized (other) {
                        prune(other, now - HOUR_MS);
                        return other.isEmpty();
                    }
                });
            }

            int maxPerMinute = properties.getMaxMessagesPerMinute();
            if (maxPerMinute > 0) {
                int minuteCount = countSince(timestamps, now - MINUTE_MS);
                if (minuteCount >= maxPerMinute) {
                    return RateLimitDecision.rejected(
                            retryAfterSeconds(timestamps, now, MINUTE_MS),
                            "Too many chat messages. Please wait a minute and try again."
                    );
                }
            }

            int maxPerHour = properties.getMaxMessagesPerHour();
            if (maxPerHour > 0 && timestamps.size() >= maxPerHour) {
                return RateLimitDecision.rejected(
                        retryAfterSeconds(timestamps, now, HOUR_MS),
                        "Hourly chat message limit reached. Please try again later."
                );
            }

            timestamps.addLast(now);
            return RateLimitDecision.allowed();
        }
    }

    private void prune(Deque<Long> timestamps, long cutoff) {
        while (!timestamps.isEmpty() && timestamps.peekFirst() < cutoff) {
            timestamps.removeFirst();
        }
    }

    private int countSince(Deque<Long> timestamps, long cutoff) {
        int count = 0;
        Iterator<Long> iterator = timestamps.descendingIterator();
        while (iterator.hasNext()) {
            long timestamp = iterator.next();
            if (timestamp < cutoff) {
                break;
            }
            count++;
        }
        return count;
    }

    private long retryAfterSeconds(Deque<Long> timestamps, long now, long windowMs) {
        long cutoff = now - windowMs;
        Long oldestInWindow = null;
        for (Long timestamp : timestamps) {
            if (timestamp >= cutoff) {
                oldestInWindow = timestamp;
                break;
            }
        }
        if (oldestInWindow == null) {
            return 1L;
        }
        long retryAfterMs = windowMs - (now - oldestInWindow);
        return Math.max(1L, (retryAfterMs + 999L) / 1000L);
    }

    public static final class RateLimitDecision {
        private final boolean allowed;
        private final long retryAfterSeconds;
        private final String message;

        private RateLimitDecision(boolean allowed, long retryAfterSeconds, String message) {
            this.allowed = allowed;
            this.retryAfterSeconds = retryAfterSeconds;
            this.message = message;
        }

        public static RateLimitDecision allowed() {
            return new RateLimitDecision(true, 0L, null);
        }

        public static RateLimitDecision rejected(long retryAfterSeconds, String message) {
            return new RateLimitDecision(false, retryAfterSeconds, message);
        }

        public boolean isAllowed() {
            return allowed;
        }

        public long getRetryAfterSeconds() {
            return retryAfterSeconds;
        }

        public String getMessage() {
            return message;
        }
    }
}
