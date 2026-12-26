package com.graso.anitrack.game.play;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

@Component
public class PlayRateLimiter {

    public static final int ANSWERS_PER_MINUTE = 30;
    public static final int SEARCHES_PER_MINUTE = 120;

    private final Cache<String, AtomicInteger> counters = Caffeine.newBuilder()
            .expireAfterWrite(Duration.ofMinutes(1)).maximumSize(50_000).build();

    /** @throws TooManyRequestsException si esa clave superó el límite en el último minuto */
    public void check(String key, int limit) {
        if (counters.get(key, k -> new AtomicInteger()).incrementAndGet() > limit) {
            throw new TooManyRequestsException();
        }
    }
}
