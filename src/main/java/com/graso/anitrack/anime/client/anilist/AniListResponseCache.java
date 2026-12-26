package com.graso.anitrack.anime.client.anilist;

import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Guarda en la base las respuestas de AniList. Su límite de consultas es por IP y en un alojamiento
 * compartido se agota por culpa de otros: cuando rechaza una, se sirve la última respuesta conocida.
 */
@Component
@Slf4j
public class AniListResponseCache {

    private static final Duration KEEP = Duration.ofDays(30);
    /** Con demasiadas guardadas (búsquedas de usuarios) solo quedan las recientes. */
    private static final Duration KEEP_WHEN_FULL = Duration.ofDays(3);
    private static final int MAX_STORED = 3000;
    private static final Duration PAUSE_AFTER_LIMIT = Duration.ofMinutes(1);
    private static final int MAX_MISSING = 100;
    private static final int MAX_ATTEMPTS = 15;

    private record Missing(Supplier<String> request, int attempts) {
    }

    private final AniListResponseRepository repository;
    private final Clock clock;
    private final LinkedHashMap<String, Missing> missing = new LinkedHashMap<>();
    private volatile Instant limitedUntil = Instant.MIN;

    public AniListResponseCache(AniListResponseRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    /** Sin guardar nada, para pruebas del cliente. */
    public static AniListResponseCache disabled() {
        return new AniListResponseCache(null, Clock.systemUTC()) {
            @Override
            public String get(String id, Duration freshFor, Supplier<String> request) {
                return request.get();
            }
        };
    }

    public String get(String id, Duration freshFor, Supplier<String> request) {
        Optional<AniListResponse> stored = find(id);
        Instant now = clock.instant();
        if (stored.isPresent() && (stored.get().getFetchedAt().plus(freshFor).isAfter(now) || limitedUntil.isAfter(now))) {
            return stored.get().getBody();
        }
        try {
            return ask(id, request);
        } catch (RuntimeException e) {
            if (!isTemporary(e)) {
                throw e;
            }
            if (stored.isPresent()) {
                log.warn("AniList no respondió ({}); se usa la respuesta del {}", e.getMessage(), stored.get().getFetchedAt());
                return stored.get().getBody();
            }
            remember(id, new Missing(request, 0));
            throw e;
        }
    }

    /** Vuelve a intentar, de a una y sin apuro, lo que nadie pudo ver todavía. */
    @Scheduled(initialDelay = 20_000, fixedDelay = 20_000)
    public void fillMissing() {
        if (limitedUntil.isAfter(clock.instant())) {
            return;
        }
        Map.Entry<String, Missing> next;
        synchronized (missing) {
            next = missing.pollFirstEntry();
        }
        if (next == null || find(next.getKey()).isPresent()) {
            return;
        }
        try {
            ask(next.getKey(), next.getValue().request());
        } catch (RuntimeException e) {
            if (isTemporary(e) && next.getValue().attempts() < MAX_ATTEMPTS) {
                remember(next.getKey(), new Missing(next.getValue().request(), next.getValue().attempts() + 1));
            }
        }
    }

    @Scheduled(initialDelay = 600_000, fixedDelay = 21_600_000)
    public void deleteOld() {
        Instant now = clock.instant();
        repository.deleteOlderThan(now.minus(KEEP));
        if (repository.count() > MAX_STORED) {
            repository.deleteOlderThan(now.minus(KEEP_WHEN_FULL));
        }
    }

    private String ask(String id, Supplier<String> request) {
        try {
            String body = request.get();
            // con "errors" la respuesta puede estar incompleta
            if (body != null && !body.contains("\"errors\":")) {
                save(new AniListResponse(id, body, clock.instant()));
            }
            return body;
        } catch (WebClientResponseException e) {
            if (e.getStatusCode().value() == 429) {
                limitedUntil = clock.instant().plus(PAUSE_AFTER_LIMIT);
            }
            throw e;
        }
    }

    private void remember(String id, Missing request) {
        synchronized (missing) {
            if (missing.size() < MAX_MISSING) {
                missing.putIfAbsent(id, request);
            }
        }
    }

    /** Un 4xx distinto de 429 es una consulta que nunca va a funcionar; el resto (límite, 5xx, red) se pasa. */
    private static boolean isTemporary(RuntimeException e) {
        return !(e instanceof WebClientResponseException response)
                || response.getStatusCode().value() == 429 || response.getStatusCode().is5xxServerError();
    }

    private Optional<AniListResponse> find(String id) {
        try {
            return repository.findById(id);
        } catch (DataAccessException e) {
            log.warn("No se pudo leer la respuesta guardada de AniList: {}", e.getMessage());
            return Optional.empty();
        }
    }

    private void save(AniListResponse response) {
        try {
            repository.save(response);
        } catch (DataAccessException e) {
            log.warn("No se pudo guardar la respuesta de AniList: {}", e.getMessage());
        }
    }
}
