package com.graso.anitrack.translation.service;

import com.graso.anitrack.translation.client.TranslationClient;
import com.graso.anitrack.translation.client.TranslationProviderException;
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

    /** Con clave inválida no tiene sentido seguir llamando al traductor por un rato. */
    private static final Duration PAUSE_ON_AUTH_ERROR = Duration.ofHours(1);
    /**
     * Cuota agotada (DeepL 456, Azure 403001). Reintentar seguido no sirve: se deja de llamar al
     * traductor por un día y se sirve el original en inglés como definitivo (no "pendiente"), para
     * que el frontend no vuelva a consultar. Azure renueva la cuota cada mes y esto la retoma sola.
     */
    private static final Duration PAUSE_ON_QUOTA_EXCEEDED = Duration.ofHours(24);
    private static final Duration PAUSE_ON_RATE_LIMIT = Duration.ofMinutes(1);
    /** Traductor caído o lento (timeout, conexión rechazada): no hacer esperar a cada request mientras dure. */
    private static final Duration PAUSE_ON_UNREACHABLE = Duration.ofSeconds(30);
    /**
     * Cuánto espera el request a una traducción nueva antes de responder con el original.
     * El traductor suele contestar antes; si no, la traducción sigue en segundo plano y queda guardada.
     */
    private static final Duration INLINE_WAIT = Duration.ofMillis(1500);

    private static final Document.OutputSettings NO_PRETTY_PRINT = new Document.OutputSettings().prettyPrint(false);

    private final TranslationClient translationClient;
    private final DescriptionTranslationRepository repository;
    private final Executor executor;
    private final Clock clock;

    /** Una sola llamada al traductor por anime a la vez; los requests simultáneos esperan la misma. */
    private final ConcurrentHashMap<Integer, CompletableFuture<String>> inFlight = new ConcurrentHashMap<>();

    private volatile Instant pausedUntil = Instant.MIN;
    /** Hasta cuándo se considera agotada la cuota: mientras tanto la traducción no está disponible. */
    private volatile Instant quotaExceededUntil = Instant.MIN;

    @Autowired
    public DescriptionTranslationService(TranslationClient translationClient,
                                         DescriptionTranslationRepository repository,
                                         @Qualifier("translationExecutor") Executor executor) {
        this(translationClient, repository, executor, Clock.systemUTC());
    }

    DescriptionTranslationService(TranslationClient translationClient, DescriptionTranslationRepository repository,
                                  Executor executor, Clock clock) {
        this.translationClient = translationClient;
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
        if (!translationClient.isEnabled() || originalHtml == null || originalHtml.isBlank()) {
            return TranslationResult.unavailable();
        }

        String hash = hash(translationClient.getTargetLang() + "\n" + originalHtml);
        Optional<DescriptionTranslation> stored = findStored(animeId);

        if (stored.isPresent() && stored.get().getSourceHash().equals(hash)) {
            return TranslationResult.translated(stored.get().getTranslatedHtml());
        }

        // Una traducción guardada de un original anterior no se sirve: no coincidiría con
        // descriptionOriginal ("Ver original" mostraría otro texto).
        if (isQuotaExceeded()) {
            return TranslationResult.unavailable();
        }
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
            if (translated != null) {
                return TranslationResult.translated(translated);
            }
            return isQuotaExceeded() ? TranslationResult.unavailable() : TranslationResult.pendingResult();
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

    /** Devuelve la traducción, o null si el traductor falló (ya registrado y, si corresponde, pausado). */
    private String translateAndStore(int animeId, String originalHtml, String hash) {
        String translated;
        try {
            translated = Jsoup.clean(translationClient.translateHtml(originalHtml), "", Safelist.basic(), NO_PRETTY_PRINT);
        } catch (TranslationProviderException e) {
            handleProviderError(animeId, e);
            return null;
        } catch (RuntimeException e) {
            if (isUnreachable(e)) {
                pausedUntil = clock.instant().plus(PAUSE_ON_UNREACHABLE);
                log.warn("El traductor no responde ({}): se pausan las traducciones por {}", e.toString(), PAUSE_ON_UNREACHABLE);
            } else {
                log.warn("No se pudo traducir la descripción del anime {}: {}", animeId, e.toString());
            }
            return null;
        }

        save(new DescriptionTranslation(animeId, hash, translated, LocalDateTime.now(clock)));
        return translated;
    }

    private boolean isQuotaExceeded() {
        return clock.instant().isBefore(quotaExceededUntil);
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
            log.warn("No se pudo guardar la traducción del anime {} (se volverá a pedir al traductor): {}",
                    translation.getAnimeId(), e.toString());
        }
    }

    private void handleProviderError(int animeId, TranslationProviderException e) {
        switch (e.getReason()) {
            case QUOTA_EXCEEDED -> {
                quotaExceededUntil = clock.instant().plus(PAUSE_ON_QUOTA_EXCEEDED);
                log.error("{}: cuota agotada, se sirve el original en inglés y no se llama al traductor por {}",
                        e.getMessage(), PAUSE_ON_QUOTA_EXCEEDED);
            }
            case INVALID_KEY -> {
                pausedUntil = clock.instant().plus(PAUSE_ON_AUTH_ERROR);
                log.error("{}: clave inválida, se pausan las traducciones por {}", e.getMessage(), PAUSE_ON_AUTH_ERROR);
            }
            case RATE_LIMITED -> {
                pausedUntil = clock.instant().plus(PAUSE_ON_RATE_LIMIT);
                log.warn("{}: demasiadas peticiones, se pausan las traducciones por {}", e.getMessage(), PAUSE_ON_RATE_LIMIT);
            }
            default -> log.warn("{} al traducir el anime {}", e.getMessage(), animeId);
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
