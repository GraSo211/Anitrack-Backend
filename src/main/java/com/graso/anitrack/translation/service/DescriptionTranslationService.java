package com.graso.anitrack.translation.service;

import com.graso.anitrack.translation.client.DeepLClient;
import com.graso.anitrack.translation.model.DescriptionTranslation;
import com.graso.anitrack.translation.repository.DescriptionTranslationRepository;
import lombok.extern.slf4j.Slf4j;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.safety.Safelist;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

@Slf4j
@Service
public class DescriptionTranslationService {

    /** Tras agotar la cuota (456) o con clave inválida (403) no tiene sentido seguir llamando a DeepL. */
    private static final Duration PAUSE_ON_QUOTA_OR_AUTH_ERROR = Duration.ofHours(1);
    private static final Duration PAUSE_ON_RATE_LIMIT = Duration.ofMinutes(1);
    /** DeepL caído o lento (timeout, conexión rechazada): no hacer esperar a cada request mientras dure. */
    private static final Duration PAUSE_ON_UNREACHABLE = Duration.ofSeconds(30);
    /**
     * Cuánto espera el request a una traducción nueva antes de responder con el original.
     * DeepL suele contestar antes; si no, la traducción sigue en segundo plano y queda guardada.
     */
    private static final Duration INLINE_WAIT = Duration.ofMillis(1500);

    private static final Document.OutputSettings NO_PRETTY_PRINT = new Document.OutputSettings().prettyPrint(false);

    private final DeepLClient deepLClient;
    private final DescriptionTranslationRepository repository;
    private final Executor executor;
    private final Clock clock;

    /** Una sola llamada a DeepL por anime a la vez; los requests simultáneos esperan la misma. */
    private final ConcurrentHashMap<Integer, CompletableFuture<String>> inFlight = new ConcurrentHashMap<>();

    private volatile Instant pausedUntil = Instant.MIN;

    @Autowired
    public DescriptionTranslationService(DeepLClient deepLClient,
                                         DescriptionTranslationRepository repository,
                                         @Qualifier("translationExecutor") Executor executor) {
        this(deepLClient, repository, executor, Clock.systemUTC());
    }

    DescriptionTranslationService(DeepLClient deepLClient, DescriptionTranslationRepository repository,
                                  Executor executor, Clock clock) {
        this.deepLClient = deepLClient;
        this.repository = repository;
        this.executor = executor;
        this.clock = clock;
    }

    /**
     * Devuelve la traducción vigente de la descripción, o un resultado sin traducción
     * (marcado como pendiente si puede haberla pronto). Nunca lanza: ante cualquier
     * problema el llamador muestra el original.
     */
    public TranslationResult translate(int animeId, String originalHtml) {
        if (!deepLClient.isEnabled() || originalHtml == null || originalHtml.isBlank()) {
            return TranslationResult.unavailable();
        }

        String hash = hash(deepLClient.getTargetLang() + "\n" + originalHtml);
        Optional<DescriptionTranslation> stored = findStored(animeId);

        if (stored.isPresent() && stored.get().getSourceHash().equals(hash)) {
            return TranslationResult.translated(stored.get().getTranslatedHtml());
        }

        // Una traducción guardada de un original anterior no se sirve: no coincidiría con
        // descriptionOriginal ("Ver original" mostraría otro texto).
        if (clock.instant().isBefore(pausedUntil)) {
            return TranslationResult.pendingResult();
        }

        CompletableFuture<String> future = inFlight.get(animeId);
        if (future == null) {
            CompletableFuture<String> created = new CompletableFuture<>();
            future = inFlight.putIfAbsent(animeId, created);
            if (future == null) {
                future = created;
                if (!start(animeId, originalHtml, hash, created)) {
                    return TranslationResult.pendingResult();
                }
            }
        }

        try {
            String translated = future.get(INLINE_WAIT.toMillis(), TimeUnit.MILLISECONDS);
            return translated != null ? TranslationResult.translated(translated) : TranslationResult.pendingResult();
        } catch (TimeoutException | ExecutionException e) {
            return TranslationResult.pendingResult();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return TranslationResult.pendingResult();
        }
    }

    private boolean start(int animeId, String originalHtml, String hash, CompletableFuture<String> future) {
        try {
            executor.execute(() -> {
                try {
                    future.complete(translateAndStore(animeId, originalHtml, hash));
                } catch (Throwable t) {
                    future.completeExceptionally(t);
                } finally {
                    inFlight.remove(animeId, future);
                }
            });
            return true;
        } catch (RejectedExecutionException e) {
            inFlight.remove(animeId, future);
            future.complete(null);
            log.warn("Cola de traducciones llena, no se traduce el anime {} por ahora", animeId);
            return false;
        }
    }

    /** Devuelve la traducción, o null si DeepL falló (ya registrado y, si corresponde, pausado). */
    private String translateAndStore(int animeId, String originalHtml, String hash) {
        String translated;
        try {
            translated = Jsoup.clean(deepLClient.translateHtml(originalHtml), "", Safelist.basic(), NO_PRETTY_PRINT);
        } catch (WebClientResponseException e) {
            handleHttpError(animeId, e);
            return null;
        } catch (RuntimeException e) {
            if (isUnreachable(e)) {
                pausedUntil = clock.instant().plus(PAUSE_ON_UNREACHABLE);
                log.warn("DeepL no responde ({}): se pausan las traducciones por {}", e.toString(), PAUSE_ON_UNREACHABLE);
            } else {
                log.warn("No se pudo traducir la descripción del anime {}: {}", animeId, e.toString());
            }
            return null;
        }

        save(new DescriptionTranslation(animeId, hash, translated, LocalDateTime.now(clock)));
        return translated;
    }

    private static boolean isUnreachable(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof WebClientRequestException || t instanceof TimeoutException) {
                return true;
            }
        }
        return false;
    }

    private Optional<DescriptionTranslation> findStored(int animeId) {
        try {
            return repository.findById(animeId);
        } catch (DataAccessException e) {
            log.warn("No se pudo leer la traducción del anime {}: {}", animeId, e.toString());
            return Optional.empty();
        }
    }

    private void save(DescriptionTranslation translation) {
        try {
            repository.save(translation);
        } catch (DataIntegrityViolationException e) {
            // Dos instancias tradujeron el mismo anime a la vez: una gana, la traducción es la misma.
            log.debug("No se guardó la traducción del anime {}: {}", translation.getAnimeId(), e.toString());
        } catch (DataAccessException e) {
            log.warn("No se pudo guardar la traducción del anime {} (se volverá a pedir a DeepL): {}",
                    translation.getAnimeId(), e.toString());
        }
    }

    private void handleHttpError(int animeId, WebClientResponseException e) {
        int status = e.getStatusCode().value();
        if (status == 456 || status == 403) {
            pausedUntil = clock.instant().plus(PAUSE_ON_QUOTA_OR_AUTH_ERROR);
            log.error("DeepL respondió {} ({}): se pausan las traducciones por {}",
                    status, status == 456 ? "cuota agotada" : "clave inválida", PAUSE_ON_QUOTA_OR_AUTH_ERROR);
        } else if (status == 429) {
            pausedUntil = clock.instant().plus(PAUSE_ON_RATE_LIMIT);
            log.warn("DeepL respondió 429: se pausan las traducciones por {}", PAUSE_ON_RATE_LIMIT);
        } else {
            log.warn("DeepL respondió {} al traducir el anime {}", status, animeId);
        }
    }

    private static String hash(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
